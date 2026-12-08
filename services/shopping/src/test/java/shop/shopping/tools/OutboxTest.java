package shop.shopping.tools;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import shop.shopping.IntegrationTest;
import shop.shopping.JsonAssert;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class OutboxTest {

    private static final String TOPIC = "outbox-test";
    private static final String ANOTHER_TOPIC = "outbox-test-other";

    @Autowired
    Outbox outbox;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    PlatformTransactionManager transactionManager;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leavesNoRowOfTheMessageItCommitted() {
        String key = UUID.randomUUID().toString();

        new TransactionTemplate(transactionManager)
                .executeWithoutResult(status -> outbox.append(TOPIC, key, new Message("B-7f3a", 2)));

        assertThat(rowsOf(TOPIC, key)).isZero();
        assertThat(capturedPayloads(key)).singleElement().satisfies(payload ->
                JsonAssert.assertThat(text(payload)).isExactlyLike("""
                        {"basketId": "B-7f3a", "revision": 2}"""));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leavesNoRowBehindWhenItsCallerBringsNoTransactionOfItsOwn() {
        String key = UUID.randomUUID().toString();

        outbox.append(TOPIC, key, new Message("B-7f3a", 2));

        assertThat(rowsOf(TOPIC, key)).isZero();
        assertThat(capturedPayloads(key)).hasSize(1);
    }

    @Test
    void writesTheTopicTheKeyAndTheJsonMessageAsOneMessage() {
        outbox.append(TOPIC, "K-1", new Message("B-7f3a", 2));

        assertThat(capturedRows("K-1")).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(TOPIC);
            assertThat(row.get("msg_key")).isEqualTo("K-1");
        });
        assertThat(capturedPayloads("K-1")).singleElement().satisfies(payload ->
                JsonAssert.assertThat(text(payload)).isExactlyLike("""
                        {"basketId": "B-7f3a", "revision": 2}"""));
        assertThat(rowsOf(TOPIC, "K-1")).isZero();
    }

    @Test
    void publishesEveryAppendOfOneKeyAsItsOwnMessageEvenWhenThePayloadRepeats() {
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 3));

        assertThat(capturedPayloads("K-returns")).hasSize(3);
        assertThat(rowsOf(TOPIC, "K-returns")).isZero();
    }

    @Test
    void publishesTheSameKeyUnderAnotherTopicAsItsOwnMessage() {
        outbox.append(TOPIC, "K-shared", new Message("B-7f3a", 2));
        outbox.append(ANOTHER_TOPIC, "K-shared", new Message("B-7f3a", 2));

        assertThat(capturedRows("K-shared")).extracting(row -> row.get("topic"))
                .containsExactlyInAnyOrder(TOPIC, ANOTHER_TOPIC);
        assertThat(rowsOf(TOPIC, "K-shared")).isZero();
    }

    @Test
    void writesATombstoneThatCarriesNoValueAtAll() {
        outbox.delete(TOPIC, "K-tombstone");

        assertThat(capturedRows("K-tombstone")).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(TOPIC);
            assertThat(row.get("msg_key")).isEqualTo("K-tombstone");
        });
        assertThat(capturedPayloads("K-tombstone")).singleElement().satisfies(payload ->
                assertThat(payload).isNull());
        assertThat(rowsOf(TOPIC, "K-tombstone")).isZero();
    }

    @Test
    void keepsAnEmptyPayloadDistinctFromATombstone() {
        jdbc.update("insert into outbox (topic, msg_key, payload) values (?, ?, ?)", TOPIC, "K-empty", new byte[0]);
        jdbc.update("delete from outbox where topic = ? and msg_key = ?", TOPIC, "K-empty");
        outbox.delete(TOPIC, "K-null");

        assertThat(capturedPayloads("K-empty")).singleElement().satisfies(payload -> assertThat(payload).isEmpty());
        assertThat(capturedPayloads("K-null")).singleElement().satisfies(payload -> assertThat(payload).isNull());
    }

    private int rowsOf(String topic, String key) {
        return jdbc.queryForObject("select count(*) from outbox where topic = ? and msg_key = ?",
                Integer.class, topic, key);
    }

    private List<Map<String, Object>> capturedRows(String key) {
        return jdbc.queryForList("select topic, msg_key from outbox_capture where msg_key = ? order by id", key);
    }

    private List<byte[]> capturedPayloads(String key) {
        return jdbc.queryForList("select payload from outbox_capture where msg_key = ? order by id", byte[].class, key);
    }

    private static String text(byte[] payload) {
        return new String(payload, StandardCharsets.UTF_8);
    }

    record Message(String basketId, long revision) {
    }
}
