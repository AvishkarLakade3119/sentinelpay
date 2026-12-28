package sentinelpay.api;

import java.net.http.HttpClient;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

/** Read only, and under /api/review so only analysts can call it. It never changes a payment. */
@RestController
class CopilotController {
    private final JdbcTemplate db;
    private final RestClient client;

    CopilotController(JdbcTemplate db, @Value("${app.fraud-url}") String url,
                      @Value("${app.service-token}") String token) {
        this.db = db;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1).connectTimeout(Duration.ofMillis(500)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory)
                .defaultHeader("X-Service-Token", token).build();
    }

    @GetMapping("/api/review/payments/{id}/explanation")
    Map<?, ?> explain(@PathVariable("id") String id) {
        var rows = db.queryForList("select p.payer, p.amount, p.device_id, p.ip, p.created_at, u.created_at as joined "
                + "from payment p join app_user u on u.username = p.payer where p.id = ?", id);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "payment not found");
        var p = rows.get(0);
        var at = (Timestamp) p.get("created_at");
        var previous = db.queryForList("select device_id, ip from payment where payer = ? and created_at < ? "
                + "order by created_at desc limit 1", p.get("payer"), at);
        Long velocity = db.queryForObject("select count(*) from payment where payer = ? and created_at < ? "
                + "and created_at >= cast(? as timestamptz) - interval '1 hour'", Long.class, p.get("payer"), at, at);
        var body = Map.of("transaction_id", id, "amount", p.get("amount"), "currency", "INR",
                "device_changed", !previous.isEmpty() && !previous.get(0).get("device_id").equals(p.get("device_id")),
                "ip_changed", !previous.isEmpty() && !previous.get(0).get("ip").equals(p.get("ip")),
                "transaction_velocity", Math.min(velocity, 10_000L),
                "account_age_days", Duration.between(((Timestamp) p.get("joined")).toInstant(), at.toInstant()).toDays());
        try {
            return client.post().uri("/api/v1/copilot/explain").body(body).retrieve().body(Map.class);
        } catch (Exception e) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "copilot is unavailable");
        }
    }
}
