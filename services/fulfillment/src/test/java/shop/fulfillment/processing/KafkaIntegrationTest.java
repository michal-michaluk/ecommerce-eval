package shop.fulfillment.processing;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import jakarta.persistence.EntityManager;

import java.util.List;
import java.util.Map;

import shop.fulfillment.IntegrationTest;
import shop.fulfillment.TestTransaction;
import shop.fulfillment.kernel.OrderFixture;
import shop.fulfillment.kernel.OrderProcessingId;
import shop.fulfillment.kernel.ProcessingFixture;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class KafkaIntegrationTest {

    @Autowired
    DocumentOrderProcessingRepository processings;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transactions;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    EntityManager entityManager;

    @Test
    void publishesOneMessagePerChangedSaveUnderTheAggregateKey() {
        OrderProcessingId processingId = processings.nextIdentity();

        processings.save(AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder()));

        assertThat(publishedFor(processingId)).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(KafkaIntegration.TOPIC);
            assertThat(row.get("msg_key")).isEqualTo(processingId.value());
        });
        assertThat(rowsFor(processingId)).isZero();
    }

    @Test
    void publishesTheMessageOfTheSnapshotItPublished() {
        OrderProcessingId processingId = processings.nextIdentity();
        OrderFulfillmentProcess processing = AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder());

        processings.save(processing);

        assertThat(payloadFor(processingId)).isEqualTo(mapper.writeValueAsBytes(
                KafkaIntegration.ProcessingMessage.from(processing.toSnapshot())));
    }

    @Test
    void publishesNothingForASaveThatChangedNothing() {
        OrderProcessingId processingId = processings.nextIdentity();
        processings.save(AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder()));

        processings.save(rehydrated(processingId));

        assertThat(publishedFor(processingId)).hasSize(1);
    }

    @Test
    void publishesOneMessageForAChangeThatRecordedNoEvent() {
        OrderProcessingId processingId = processings.nextIdentity();
        processings.save(AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder()));
        OrderFulfillmentProcess processing = processings.get(processingId.value()).orElseThrow();
        processing.assignTo(ProcessingFixture.EMPLOYEE);
        DocumentOrderProcessingRepository.eventsEmittedFrom(processing);

        processings.save(processing);

        assertThat(publishedFor(processingId)).hasSize(2);
    }

    @Test
    void publishesNothingForATransactionThatRollsBackAfterTheSave() {
        OrderProcessingId processingId = processings.nextIdentity();
        TransactionTemplate rolledBack = new TransactionTemplate(transactions);
        rolledBack.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        rolledBack.executeWithoutResult(status -> {
            processings.save(AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder()));
            status.setRollbackOnly();
        });

        assertThat(publishedFor(processingId)).isEmpty();
    }

    @Test
    void publishesTheMessageOfACommittedSave() {
        OrderProcessingId processingId = processings.nextIdentity();

        TestTransaction.transactional(
                () -> processings.save(AggregateFixture.pendingProcessingAs(processingId, OrderFixture.anOrder())));

        assertThat(publishedFor(processingId)).hasSize(1);
        assertThat(rowsFor(processingId)).isZero();
        TestTransaction.transactional(() -> {
            jdbc.update("delete from outbox_capture where msg_key = ?", processingId.value());
            jdbc.update("delete from order_processing where processing_id = ?", processingId.value());
        });
    }

    private OrderFulfillmentProcess rehydrated(OrderProcessingId processingId) {
        entityManager.flush();
        entityManager.clear();
        return processings.get(processingId.value()).orElseThrow();
    }

    private List<Map<String, Object>> publishedFor(OrderProcessingId processingId) {
        return jdbc.queryForList("select topic, msg_key from outbox_capture where msg_key = ?",
                processingId.value());
    }

    private int rowsFor(OrderProcessingId processingId) {
        return jdbc.queryForObject("select count(*) from outbox where msg_key = ?", Integer.class,
                processingId.value());
    }

    private byte[] payloadFor(OrderProcessingId processingId) {
        return jdbc.queryForObject("select payload from outbox_capture where msg_key = ?", byte[].class,
                processingId.value());
    }
}
