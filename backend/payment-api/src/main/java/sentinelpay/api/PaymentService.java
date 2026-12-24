package sentinelpay.api;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.stream.Stream;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
class PaymentService {
    private final Repos.Users users;
    private final Repos.Wallets wallets;
    private final Repos.Payments payments;
    private final Repos.Ledger ledger;
    private final FraudClient fraud;
    private final Repos.Audit audit;
    private final Outbox outbox;
    private final io.micrometer.core.instrument.MeterRegistry meters;

    PaymentService(Repos.Users users, Repos.Wallets wallets, Repos.Payments payments,
                   Repos.Ledger ledger, FraudClient fraud, Repos.Audit audit, Outbox outbox,
                   io.micrometer.core.instrument.MeterRegistry meters) {
        this.meters = meters;
        this.outbox = outbox;
        this.audit = audit;
        this.users = users;
        this.wallets = wallets;
        this.payments = payments;
        this.ledger = ledger;
        this.fraud = fraud;
    }

    @Transactional
    public BigDecimal fundDemo(String owner, BigDecimal amount) {
        Model.Wallet wallet = lock(owner);
        BigDecimal money = amount.setScale(2);
        wallet.balance = wallet.balance.add(money);
        String id = "FUND-" + UUID.randomUUID().toString().substring(0, 30);
        ledger.save(new Model.LedgerEntry(id, "DEMO-FUNDING", money.negate()));
        ledger.save(new Model.LedgerEntry(id, owner, money));
        return wallet.balance;
    }

    @Transactional
    public Model.Payment pay(String payer, String payee, BigDecimal amount, String key,
                             String deviceId, String ip) {
        if (payer.equals(payee)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "cannot pay yourself");
        BigDecimal money = amount.setScale(2);
        // Lock both wallets in a fixed order so concurrent payments cannot deadlock or overspend
        var locked = Stream.of(payer, payee).sorted().map(this::lock).toList();
        Model.Wallet from = locked.get(payer.compareTo(payee) < 0 ? 0 : 1);
        Model.Wallet to = locked.get(payer.compareTo(payee) < 0 ? 1 : 0);

        var previous = payments.findByPayerAndIdempotencyKey(payer, key);
        if (previous.isPresent()) {
            var p = previous.get();
            if (!p.payee.equals(payee) || p.amount.compareTo(money) != 0)
                throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency-Key reused");
            return p;
        }

        var payment = new Model.Payment();
        payment.id = "TXN-" + UUID.randomUUID();
        payment.payer = payer;
        payment.payee = payee;
        payment.amount = money;
        payment.idempotencyKey = key;
        payment.deviceId = deviceId;
        payment.ip = ip;
        payment.createdAt = Instant.now();

        if (from.balance.compareTo(money) < 0) {
            payment.status = Model.Status.DECLINED;
        } else {
            var last = payments.findFirstByPayerOrderByCreatedAtDesc(payer);
            boolean deviceChanged = last.map(p -> !p.deviceId.equals(deviceId)).orElse(false);
            boolean ipChanged = last.map(p -> !p.ip.equals(ip)).orElse(false);
            long velocity = payments.countByPayerAndCreatedAtAfter(payer, Instant.now().minus(Duration.ofHours(1)));
            long age = Duration.between(users.findById(payer).orElseThrow().createdAt, Instant.now()).toDays();
            payment.status = switch (fraud.score(payment.id, money, deviceChanged, ipChanged, velocity, age)) {
                case APPROVE -> Model.Status.COMPLETED;
                case REVIEW -> Model.Status.PENDING_REVIEW;
                case BLOCK -> Model.Status.BLOCKED;
            };
        }
        if (payment.status == Model.Status.COMPLETED) {
            from.balance = from.balance.subtract(money);
            to.balance = to.balance.add(money);
            ledger.save(new Model.LedgerEntry(payment.id, payer, money.negate()));
            ledger.save(new Model.LedgerEntry(payment.id, payee, money));
        }
        var saved = payments.save(payment);
        meters.counter("sentinelpay.payments", "status", saved.status.name()).increment();
        if (saved.status == Model.Status.BLOCKED || saved.status == Model.Status.PENDING_REVIEW) outbox.add(saved);
        return saved;
    }

    /** Analyst decision. The payment row is locked first, so it can only be decided once. */
    @Transactional
    public Model.Payment review(String id, String analyst, boolean approve, String reason) {
        var payment = payments.lock(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "payment not found"));
        if (payment.status != Model.Status.PENDING_REVIEW)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "payment is not pending review");
        if (approve) {
            Stream.of(payment.payer, payment.payee).sorted().forEach(this::lock);
            var from = wallets.findById(payment.payer).orElseThrow();
            var to = wallets.findById(payment.payee).orElseThrow();
            if (from.balance.compareTo(payment.amount) < 0) {
                payment.status = Model.Status.DECLINED;
            } else {
                from.balance = from.balance.subtract(payment.amount);
                to.balance = to.balance.add(payment.amount);
                ledger.save(new Model.LedgerEntry(id, payment.payer, payment.amount.negate()));
                ledger.save(new Model.LedgerEntry(id, payment.payee, payment.amount));
                payment.status = Model.Status.COMPLETED;
            }
        } else {
            payment.status = Model.Status.BLOCKED;
        }
        audit.save(new Model.AuditEvent(id, analyst, approve ? "APPROVE" : "REJECT", payment.status.name(), reason));
        return payment;
    }

    private Model.Wallet lock(String owner) {
        return wallets.lock(owner)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "wallet not found: " + owner));
    }
}
