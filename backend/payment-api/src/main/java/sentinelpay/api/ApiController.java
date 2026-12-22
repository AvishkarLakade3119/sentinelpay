package sentinelpay.api;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
class ApiController {
    record Credentials(@NotNull @Pattern(regexp = "[a-z0-9_]{3,30}") String username,
                       @NotNull @Size(min = 8, max = 64) String password) {}
    record Login(@NotNull @Pattern(regexp = "[a-z0-9_-]{3,30}") String username,
                 @NotNull @Size(min = 8, max = 64) String password) {}
    record Funding(@NotNull @DecimalMin("0.01") @Digits(integer = 6, fraction = 2) BigDecimal amount) {}
    record PaymentRequest(@NotBlank String payee,
                          @NotNull @DecimalMin("0.01") @Digits(integer = 7, fraction = 2) BigDecimal amount) {}
    record PaymentView(String id, String payee, BigDecimal amount, Model.Status status, Instant createdAt) {
        static PaymentView of(Model.Payment p) {
            return new PaymentView(p.id, p.payee, p.amount, p.status, p.createdAt);
        }
    }

    private final Repos.Users users;
    private final Repos.Wallets wallets;
    private final Repos.Payments payments;
    private final PaymentService service;
    private final PasswordEncoder passwords;
    private final JwtEncoder jwt;
    private final TransactionTemplate tx;

    ApiController(Repos.Users users, Repos.Wallets wallets, Repos.Payments payments, PaymentService service,
                  PasswordEncoder passwords, JwtEncoder jwt, TransactionTemplate tx) {
        this.users = users;
        this.wallets = wallets;
        this.payments = payments;
        this.service = service;
        this.passwords = passwords;
        this.jwt = jwt;
        this.tx = tx;
    }

    @PostMapping("/auth/register")
    @ResponseStatus(HttpStatus.CREATED)
    void register(@Valid @RequestBody Credentials c) {
        String hash = passwords.encode(c.password());
        try {
            tx.executeWithoutResult(status -> {
                if (users.existsById(c.username()))
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "username taken");
                users.saveAndFlush(new Model.User(c.username(), hash));
                wallets.saveAndFlush(new Model.Wallet(c.username()));
            });
        } catch (DataIntegrityViolationException e) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "username taken");
        }
    }

    @PostMapping("/auth/login")
    Map<String, String> login(@Valid @RequestBody Login c) {
        var user = users.findById(c.username())
                .filter(u -> passwords.matches(c.password(), u.passwordHash))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "bad credentials"));
        var now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(user.username).issuedAt(now)
                .expiresAt(now.plus(15, ChronoUnit.MINUTES))
                .claim("roles", List.of(user.role)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        return Map.of("access_token", jwt.encode(JwtEncoderParameters.from(header, claims)).getTokenValue(),
                "role", user.role);
    }

    @GetMapping("/wallet")
    Map<String, BigDecimal> wallet(@AuthenticationPrincipal Jwt me) {
        return Map.of("balance", wallets.findById(me.getSubject()).orElseThrow().balance);
    }

    @PostMapping("/wallet/demo-funds")
    Map<String, BigDecimal> fund(@AuthenticationPrincipal Jwt me, @Valid @RequestBody Funding f) {
        return Map.of("balance", service.fundDemo(me.getSubject(), f.amount()));
    }

    @PostMapping("/payments")
    PaymentView pay(@AuthenticationPrincipal Jwt me, @Valid @RequestBody PaymentRequest r,
                    @RequestHeader("Idempotency-Key") String key,
                    @RequestHeader(value = "X-Device-Id", defaultValue = "unknown") String device,
                    HttpServletRequest http) {
        if (key.isBlank() || key.length() > 64 || device.length() > 64)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "invalid header");
        return PaymentView.of(service.pay(me.getSubject(), r.payee(), r.amount(), key, device, http.getRemoteAddr()));
    }

    @GetMapping("/payments")
    List<PaymentView> history(@AuthenticationPrincipal Jwt me) {
        return payments.findTop50ByPayerOrderByCreatedAtDesc(me.getSubject()).stream().map(PaymentView::of).toList();
    }
}
