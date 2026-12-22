package sentinelpay.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/review")
class ReviewController {
    record Held(String id, String payer, String payee, BigDecimal amount, Model.Status status, Instant createdAt) {
        static Held of(Model.Payment p) {
            return new Held(p.id, p.payer, p.payee, p.amount, p.status, p.createdAt);
        }
    }
    record Decision(@NotNull Boolean approve, @NotBlank @Size(max = 200) String reason) {}
    record Event(String paymentId, String analyst, String decision, String result, String reason, Instant createdAt) {}

    private final Repos.Payments payments;
    private final Repos.Audit audit;
    private final PaymentService service;

    ReviewController(Repos.Payments payments, Repos.Audit audit, PaymentService service) {
        this.payments = payments;
        this.audit = audit;
        this.service = service;
    }

    @GetMapping("/payments")
    List<Held> queue() {
        return payments.findTop100ByStatusOrderByCreatedAtAsc(Model.Status.PENDING_REVIEW).stream().map(Held::of).toList();
    }

    @PostMapping("/payments/{id}")
    Held decide(@AuthenticationPrincipal Jwt me, @PathVariable("id") String id, @Valid @RequestBody Decision d) {
        return Held.of(service.review(id, me.getSubject(), d.approve(), d.reason()));
    }

    @GetMapping("/audit")
    List<Event> history() {
        return audit.findTop20ByOrderByCreatedAtDesc().stream()
                .map(e -> new Event(e.paymentId, e.analyst, e.decision, e.result, e.reason, e.createdAt)).toList();
    }
}
