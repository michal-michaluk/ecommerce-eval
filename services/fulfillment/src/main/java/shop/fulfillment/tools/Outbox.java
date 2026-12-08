package shop.fulfillment.tools;

import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.databind.ObjectMapper;

@Component
@Transactional
@AllArgsConstructor
public class Outbox {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public void append(String topic, String key, Object message) {
        writeThenForget(topic, key, mapper.writeValueAsBytes(message));
    }

    public void delete(String topic, String key) {
        writeThenForget(topic, key, null);
    }

    private void writeThenForget(String topic, String key, byte[] payload) {
        Long id = jdbc.queryForObject("""
                insert into outbox (topic, msg_key, payload) values (?, ?, ?) returning id""",
                Long.class, topic, key, payload);
        jdbc.update("delete from outbox where id = ?", id);
    }
}
