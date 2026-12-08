package shop.fulfillment.tools;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import shop.fulfillment.IntegrationTest;
import shop.fulfillment.TestTransaction;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;

@IntegrationTest
class OutboxTest {

    private static final String PARCEL = "parcel";
    private static final String PROCESS = "fulfillment-process";

    @Autowired
    Outbox outbox;
    @Autowired
    JdbcTemplate jdbc;
    @Autowired
    ObjectMapper mapper;

    @Test
    void leavesNoRowOfTheMessageItCommitted() {
        String key = UUID.randomUUID().toString();
        Map<String, String> message = message("PARCEL_REGISTERED");

        TestTransaction.transactional(() -> outbox.append(PARCEL, key, message));

        assertThat(rowsOf(PARCEL, key)).isZero();
        assertThat(capturedPayloads(key)).singleElement().satisfies(payload ->
                assertThat(payload).isEqualTo(mapper.writeValueAsBytes(message)));
    }

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void leavesNoRowBehindWhenItsCallerBringsNoTransactionOfItsOwn() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));

        assertThat(rowsOf(PARCEL, key)).isZero();
        assertThat(capturedPayloads(key)).hasSize(1);
    }

    @Test
    void writesTheTopicTheKeyAndTheBytesTheSidecarPublishesAsOneMessage() {
        String key = UUID.randomUUID().toString();
        Map<String, String> message = message("PARCEL_IN_TRANSIT");

        outbox.append(PARCEL, key, message);

        assertThat(capturedRows(key)).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(PARCEL);
            assertThat(row.get("msg_key")).isEqualTo(key);
        });
        assertThat(capturedPayloads(key)).singleElement().satisfies(payload ->
                assertThat(payload).isEqualTo(mapper.writeValueAsBytes(message)));
        assertThat(rowsOf(PARCEL, key)).isZero();
    }

    @Test
    void publishesEveryAppendOfOneKeyAsItsOwnMessageEvenWhenThePayloadRepeats() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, key, message("PARCEL_IN_TRANSIT"));

        assertThat(capturedPayloads(key)).hasSize(3);
        assertThat(rowsOf(PARCEL, key)).isZero();
    }

    @Test
    void publishesTheSameKeyUnderAnotherTopicAsItsOwnMessage() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PROCESS, key, message("PARCEL_REGISTERED"));

        assertThat(capturedRows(key)).extracting(row -> row.get("topic"))
                .containsExactlyInAnyOrder(PARCEL, PROCESS);
        assertThat(rowsOf(PARCEL, key)).isZero();
    }

    @Test
    void writesATombstoneThatCarriesNoValueAtAll() {
        String key = UUID.randomUUID().toString();

        outbox.delete(PARCEL, key);

        assertThat(capturedRows(key)).singleElement().satisfies(row -> {
            assertThat(row.get("topic")).isEqualTo(PARCEL);
            assertThat(row.get("msg_key")).isEqualTo(key);
        });
        assertThat(capturedPayloads(key)).singleElement().satisfies(payload -> assertThat(payload).isNull());
        assertThat(rowsOf(PARCEL, key)).isZero();
    }

    @Test
    void keepsAnEmptyPayloadDistinctFromATombstone() {
        String empty = UUID.randomUUID().toString();
        String tombstone = UUID.randomUUID().toString();

        jdbc.update("insert into outbox (topic, msg_key, payload) values (?, ?, ?)", PARCEL, empty, new byte[0]);
        jdbc.update("delete from outbox where topic = ? and msg_key = ?", PARCEL, empty);
        outbox.delete(PARCEL, tombstone);

        assertThat(capturedPayloads(empty)).singleElement().satisfies(payload -> assertThat(payload).isEmpty());
        assertThat(capturedPayloads(tombstone)).singleElement().satisfies(payload -> assertThat(payload).isNull());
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

    private static Map<String, String> message(String legState) {
        return Map.of("legState", legState);
    }
}
