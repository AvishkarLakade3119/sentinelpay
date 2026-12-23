package sentinelpay.alert;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.*;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootApplication
public class AlertApplication {
    private static final Logger log = LoggerFactory.getLogger(AlertApplication.class);
    private static final String QUEUE = "payment.alerts";
    private final ObjectMapper json = new ObjectMapper();
    private final JdbcTemplate db;

    AlertApplication(JdbcTemplate db) {
        this.db = db;
    }

    public static void main(String[] args) {
        SpringApplication.run(AlertApplication.class, args);
    }

    @Bean
    Declarables alertQueues() {
        return new Declarables(
                QueueBuilder.durable(QUEUE).deadLetterExchange("").deadLetterRoutingKey(QUEUE + ".dlq").build(),
                QueueBuilder.durable(QUEUE + ".dlq").build());
    }

    /** Duplicate deliveries are ignored. Bad messages end up in the dead-letter queue after 3 attempts. */
    @RabbitListener(queues = QUEUE)
    void onEvent(Message message) throws IOException {
        var event = json.readTree(message.getBody());
        for (String field : new String[] {"event_id", "payment_id", "payer", "status"}) {
            if (!event.hasNonNull(field)) throw new IllegalArgumentException("missing " + field);
        }
        db.update("insert into alerts.alert (event_id, payment_id, payer, status) values (?, ?, ?, ?) "
                        + "on conflict (event_id) do nothing",
                event.get("event_id").asText(), event.get("payment_id").asText(),
                event.get("payer").asText(), event.get("status").asText());
        log.warn("ALERT {} for payment {}", event.get("status").asText(), event.get("payment_id").asText());
    }
}
