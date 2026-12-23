package sentinelpay.api;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Events are saved in the payment's own transaction and published afterwards (at least once). */
@Component
class Outbox {
    static final String QUEUE = "payment.alerts";
    private final JdbcTemplate db;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    Outbox(JdbcTemplate db, RabbitTemplate rabbit, ObjectMapper json) {
        this.db = db;
        this.rabbit = rabbit;
        this.json = json;
    }

    @Bean
    Declarables alertQueues() {
        return new Declarables(
                QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(QUEUE + ".dlq").build(),
                QueueBuilder.durable(QUEUE + ".dlq").build());
    }

    public void add(Model.Payment p) {
        String id = UUID.randomUUID().toString();
        try {
            db.update("insert into outbox_event (id, payload) values (?, ?)", id, json.writeValueAsString(Map.of(
                    "event_id", id, "payment_id", p.id, "payer", p.payer, "status", p.status.name())));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException(e);
        }
    }

    @Scheduled(fixedDelay = 2000)
    @Transactional
    public void publish() {
        var rows = db.queryForList("select id, payload from outbox_event where published_at is null "
                + "order by created_at limit 20 for update skip locked");
        for (var row : rows) {
            var message = MessageBuilder.withBody(((String) row.get("payload")).getBytes(StandardCharsets.UTF_8))
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT).build();
            rabbit.invoke(ops -> {
                ops.send("", QUEUE, message);
                ops.waitForConfirmsOrDie(5000);
                return null;
            });
            db.update("update outbox_event set published_at = now() where id = ?", row.get("id"));
        }
    }
}
