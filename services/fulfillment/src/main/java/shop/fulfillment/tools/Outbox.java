package shop.fulfillment.tools;

import lombok.AllArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import tools.jackson.databind.ObjectMapper;

@Component
@AllArgsConstructor
public class Outbox {

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;

    public void append(String topic, String key, Object message) {
        byte[] payload = mapper.writeValueAsBytes(message);
        jdbc.update("""
                insert into outbox (topic, msg_key, payload)
                select ?, ?, ?
                where (select payload from outbox where topic = ? and msg_key = ? order by id desc limit 1)
                    is distinct from ?::bytea""", topic, key, payload, topic, key, payload);
    }
}
