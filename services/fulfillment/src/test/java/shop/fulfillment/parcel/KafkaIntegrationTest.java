package shop.fulfillment.parcel;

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
import shop.fulfillment.kernel.CarrierFixture;
import shop.fulfillment.kernel.Leg;
import shop.fulfillment.kernel.ParcelId;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class KafkaIntegrationTest {

    @Autowired
    DocumentParcelRepository parcels;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    PlatformTransactionManager transactions;
    @Autowired
    ObjectMapper mapper;
    @Autowired
    EntityManager entityManager;

    @Test
    void appendsOneOutboxRowPerChangedSaveUnderTheParcelKey() {
        ParcelId parcelId = parcels.nextIdentity();

        parcels.save(ParcelFixture.aRegisteredParcel(parcelId));

        assertThat(rowsFor(parcelId)).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(KafkaIntegration.TOPIC);
            assertThat(row.get("msg_key")).isEqualTo(parcelId.value());
        });
    }

    @Test
    void appendsTheMessageOfTheSnapshotItPublished() {
        ParcelId parcelId = parcels.nextIdentity();
        ParcelEditor parcel = ParcelFixture.aRegisteredParcel(parcelId);

        parcels.save(parcel);

        assertThat(payloadFor(parcelId))
                .isEqualTo(mapper.writeValueAsBytes(KafkaIntegration.ParcelMessage.from(parcel.toSnapshot())));
    }

    @Test
    void appendsNoRowForASaveThatChangedNothing() {
        ParcelId parcelId = parcels.nextIdentity();
        parcels.save(ParcelFixture.aRegisteredParcel(parcelId));

        parcels.save(rehydrated(parcelId));

        assertThat(rowsFor(parcelId)).hasSize(1);
    }

    @Test
    void appendsOneRowForAChangeThatRecordedNoEvent() {
        ParcelId parcelId = parcels.nextIdentity();
        parcels.save(ParcelFixture.aRegisteredParcel(parcelId));
        ParcelEditor parcel = rehydrated(parcelId);
        parcel.applyNotification(CarrierFixture.aLegObservation(Leg.L3));
        DocumentParcelRepository.eventsEmittedFrom(parcel);

        parcels.save(parcel);

        assertThat(rowsFor(parcelId)).hasSize(2);
    }

    @Test
    void appendsNoRowForATransactionThatRollsBackAfterTheSave() {
        ParcelId parcelId = parcels.nextIdentity();
        TransactionTemplate rolledBack = new TransactionTemplate(transactions);
        rolledBack.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        rolledBack.executeWithoutResult(status -> {
            parcels.save(ParcelFixture.aRegisteredParcel(parcelId));
            status.setRollbackOnly();
        });

        assertThat(rowsFor(parcelId)).isEmpty();
    }

    private ParcelEditor rehydrated(ParcelId parcelId) {
        entityManager.flush();
        entityManager.clear();
        return parcels.get(parcelId).orElseThrow();
    }

    private List<Map<String, Object>> rowsFor(ParcelId parcelId) {
        return jdbc.queryForList("select topic, msg_key from outbox where msg_key = ?", parcelId.value());
    }

    private byte[] payloadFor(ParcelId parcelId) {
        return jdbc.queryForObject("select payload from outbox where msg_key = ?", byte[].class, parcelId.value());
    }
}
