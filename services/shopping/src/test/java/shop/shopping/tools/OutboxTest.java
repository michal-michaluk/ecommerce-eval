package shop.shopping.tools;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.Map;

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

    @Test
    void appendsTheTopicTheKeyAndTheJsonMessageAsOnePendingRow() {
        outbox.append(TOPIC, "K-1", new Message("B-7f3a", 2));

        Map<String, Object> row = jdbc.queryForMap("""
                select topic, msg_key, payload, headers::text as headers, attempts, published_at, last_error
                from outbox where topic = ? and msg_key = ?""", TOPIC, "K-1");

        assertThat(row).containsEntry("topic", TOPIC).containsEntry("msg_key", "K-1");
        JsonAssert.assertThat(text(row.get("payload"))).isExactlyLike("""
                {"basketId": "B-7f3a", "revision": 2}""");
        assertThat(row).containsEntry("headers", "{}").containsEntry("attempts", 0);
        assertThat(row.get("published_at")).isNull();
        assertThat(row.get("last_error")).isNull();
    }

    @Test
    void appendsNoRowForAPayloadThatRepeatsTheLastOneOfItsKey() {
        outbox.append(TOPIC, "K-repeat", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-repeat", new Message("B-7f3a", 2));

        assertThat(rowsOf(TOPIC, "K-repeat")).isEqualTo(1);
    }

    @Test
    void appendsARowForAPayloadThatDiffersFromTheLastOneOfItsKey() {
        outbox.append(TOPIC, "K-differs", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-differs", new Message("B-7f3a", 3));

        assertThat(rowsOf(TOPIC, "K-differs")).isEqualTo(2);
    }

    @Test
    void appendsThreeRowsWhenThePayloadReturnsToAnEarlierValueOfItsKey() {
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 3));
        outbox.append(TOPIC, "K-returns", new Message("B-7f3a", 2));

        assertThat(rowsOf(TOPIC, "K-returns")).isEqualTo(3);
    }

    @Test
    void appendsTheIdenticalPayloadOfEachKeyAndSkipsItsRepeats() {
        outbox.append(TOPIC, "K-left", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-right", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-left", new Message("B-7f3a", 2));
        outbox.append(TOPIC, "K-right", new Message("B-7f3a", 2));

        assertThat(rowsOf(TOPIC, "K-left")).isEqualTo(1);
        assertThat(rowsOf(TOPIC, "K-right")).isEqualTo(1);
    }

    @Test
    void appendsTheIdenticalPayloadOfTheSameKeyUnderAnotherTopic() {
        outbox.append(TOPIC, "K-shared", new Message("B-7f3a", 2));
        outbox.append(ANOTHER_TOPIC, "K-shared", new Message("B-7f3a", 2));

        assertThat(rowsOf(TOPIC, "K-shared")).isEqualTo(1);
        assertThat(rowsOf(ANOTHER_TOPIC, "K-shared")).isEqualTo(1);
    }

    private int rowsOf(String topic, String key) {
        return jdbc.queryForObject("select count(*) from outbox where topic = ? and msg_key = ?",
                Integer.class, topic, key);
    }

    private static String text(Object payload) {
        return new String((byte[]) payload, StandardCharsets.UTF_8);
    }

    record Message(String basketId, long revision) {
    }
}
