package sentinelpay.api;

import java.math.BigDecimal;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

@Component
class FraudClient {
    enum Decision { APPROVE, REVIEW, BLOCK }
    record Score(Decision decision) {}

    private static final Logger log = LoggerFactory.getLogger(FraudClient.class);
    private final RestClient client;
    private final io.micrometer.core.instrument.Counter failures;

    FraudClient(@Value("${app.fraud-url}") String url, @Value("${app.service-token}") String token,
                io.micrometer.core.instrument.MeterRegistry meters,
                io.micrometer.observation.ObservationRegistry observations) {
        this.failures = meters.counter("sentinelpay.fraud.failures");
        var http = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofMillis(500)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(2));
        this.client = RestClient.builder().observationRegistry(observations).baseUrl(url).requestFactory(factory)
                .defaultHeader("X-Service-Token", token).build();
    }

    /** Any failure holds the payment for review. It never approves. */
    Decision score(String id, BigDecimal amount, boolean deviceChanged, boolean ipChanged,
                   long velocity, long accountAgeDays) {
        try {
            var body = Map.of("transaction_id", id, "amount", amount, "currency", "INR",
                    "device_changed", deviceChanged, "ip_changed", ipChanged,
                    "transaction_velocity", Math.min(velocity, 10_000), "account_age_days", accountAgeDays);
            Score score = client.post().uri("/api/v1/fraud/score").body(body).retrieve().body(Score.class);
            if (score != null && score.decision() != null) return score.decision();
        } catch (Exception e) {
            failures.increment();
            log.warn("fraud scoring failed for {}: {}", id, e.toString(), e);
        }
        return Decision.REVIEW;
    }
}
