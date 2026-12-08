package shop.fulfillment.tools;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Map;
import java.util.UUID;

import shop.fulfillment.IntegrationTest;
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
    void appendsTheMessageAsJsonUnderTheTopicAndKeyTheRelayPublishes() {
        String key = UUID.randomUUID().toString();
        Map<String, String> message = message("PARCEL_REGISTERED");

        outbox.append(PARCEL, key, message);

        Map<String, Object> row = jdbc.queryForMap("select id, topic, msg_key, payload, headers::text as headers,"
                + " created_at, published_at, attempts, last_error from outbox where msg_key = ?", key);
        assertThat(row.get("id")).isNotNull();
        assertThat(row.get("topic")).isEqualTo(PARCEL);
        assertThat((byte[]) row.get("payload")).isEqualTo(mapper.writeValueAsBytes(message));
        assertThat(row.get("headers")).isEqualTo("{}");
        assertThat(row.get("created_at")).isNotNull();
        assertThat(row.get("published_at")).isNull();
        assertThat(row.get("attempts")).isEqualTo(0);
        assertThat(row.get("last_error")).isNull();
    }

    @Test
    void appendsNoRowForAPayloadThatRepeatsTheLastOneOfItsKey() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));

        assertThat(rowsOf(PARCEL, key)).isEqualTo(1);
    }

    @Test
    void appendsARowForAPayloadThatDiffersFromTheLastOneOfItsKey() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, key, message("PARCEL_IN_TRANSIT"));

        assertThat(rowsOf(PARCEL, key)).isEqualTo(2);
    }

    @Test
    void appendsThreeRowsWhenThePayloadReturnsToAnEarlierValueOfItsKey() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, key, message("PARCEL_IN_TRANSIT"));
        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));

        assertThat(rowsOf(PARCEL, key)).isEqualTo(3);
    }

    @Test
    void appendsTheIdenticalPayloadOfEachKeyAndSkipsItsRepeats() {
        String left = UUID.randomUUID().toString();
        String right = UUID.randomUUID().toString();

        outbox.append(PARCEL, left, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, right, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, left, message("PARCEL_REGISTERED"));
        outbox.append(PARCEL, right, message("PARCEL_REGISTERED"));

        assertThat(rowsOf(PARCEL, left)).isEqualTo(1);
        assertThat(rowsOf(PARCEL, right)).isEqualTo(1);
    }

    @Test
    void appendsTheIdenticalPayloadOfTheSameKeyUnderAnotherTopic() {
        String key = UUID.randomUUID().toString();

        outbox.append(PARCEL, key, message("PARCEL_REGISTERED"));
        outbox.append(PROCESS, key, message("PARCEL_REGISTERED"));

        assertThat(rowsOf(PARCEL, key)).isEqualTo(1);
        assertThat(rowsOf(PROCESS, key)).isEqualTo(1);
    }

    private int rowsOf(String topic, String key) {
        return jdbc.queryForObject("select count(*) from outbox where topic = ? and msg_key = ?",
                Integer.class, topic, key);
    }

    private static Map<String, String> message(String legState) {
        return Map.of("legState", legState);
    }
}
