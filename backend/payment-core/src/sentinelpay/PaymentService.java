package sentinelpay;
import java.math.BigDecimal;
import java.util.*;

/**
 * In-memory payment rules (INR only). Every method is synchronized, which is simple and correct
 * for one process. A real deployment needs database transactions and unique constraints instead.
 */
public final class PaymentService {
    public enum Status { COMPLETED, PENDING_REVIEW, BLOCKED, DECLINED }
    public record Payment(String id, String payer, String payee, BigDecimal amount, Status status) {}
    public record Entry(String transactionId, String wallet, BigDecimal delta) {}
    public static final class KeyReused extends RuntimeException {}

    private record Request(String payee, BigDecimal amount) {}
    private record Stored(Request request, String paymentId) {}

    private final RiskScorer scorer;
    private final Map<String, BigDecimal> balances = new HashMap<>();
    private final Map<List<String>, Stored> keys = new HashMap<>();
    private final Map<String, Payment> payments = new HashMap<>();
    private final List<Entry> ledger = new ArrayList<>();

    public PaymentService(RiskScorer scorer) { this.scorer = scorer; }

    public synchronized void fundDemo(String wallet, BigDecimal amount) {
        String id = "FUND-" + UUID.randomUUID();
        post(id, "DEMO-FUNDING", wallet, money(amount));
    }

    public synchronized BigDecimal balance(String wallet) {
        return balances.getOrDefault(wallet, BigDecimal.ZERO.setScale(2));
    }

    public synchronized List<Entry> ledger() { return List.copyOf(ledger); }

    /** The caller must pass the authenticated user as payer. */
    public synchronized Payment pay(String key, String payer, String payee, BigDecimal amount,
                                    RiskScorer.Signals signals) {
        if (key == null || key.isBlank()) throw new IllegalArgumentException("Idempotency-Key required");
        if (payer.equals(payee)) throw new IllegalArgumentException("payer and payee must differ");
        var request = new Request(payee, money(amount));
        var scope = List.of(payer, key);
        Stored previous = keys.get(scope);
        if (previous != null) {
            if (!previous.request().equals(request)) throw new KeyReused();
            return payments.get(previous.paymentId());
        }
        String id = "TXN-" + UUID.randomUUID();
        Status status;
        if (balance(payer).compareTo(request.amount()) < 0) {
            status = Status.DECLINED;
        } else {
            Decision d;
            try { d = scorer.score(id, request.amount(), signals); }
            catch (Exception e) {
                if (e instanceof InterruptedException) Thread.currentThread().interrupt();
                d = Decision.REVIEW;
            }
            status = switch (d) {
                case APPROVE -> Status.COMPLETED;
                case REVIEW -> Status.PENDING_REVIEW;
                case BLOCK -> Status.BLOCKED;
            };
        }
        if (status == Status.COMPLETED) post(id, payer, payee, request.amount());
        var payment = new Payment(id, payer, payee, request.amount(), status);
        payments.put(id, payment);
        keys.put(scope, new Stored(request, id));
        return payment;
    }

    /** Analyst decision on a held payment. Funds are re-checked at approval time. */
    public synchronized Payment review(String paymentId, boolean approve) {
        Payment p = payments.get(paymentId);
        if (p == null || p.status() != Status.PENDING_REVIEW)
            throw new IllegalStateException("payment is not pending review");
        Status status = !approve ? Status.BLOCKED
                : balance(p.payer()).compareTo(p.amount()) < 0 ? Status.DECLINED : Status.COMPLETED;
        if (status == Status.COMPLETED) post(p.id(), p.payer(), p.payee(), p.amount());
        var updated = new Payment(p.id(), p.payer(), p.payee(), p.amount(), status);
        payments.put(p.id(), updated);
        return updated;
    }

    private void post(String id, String from, String to, BigDecimal amount) {
        ledger.add(new Entry(id, from, amount.negate()));
        ledger.add(new Entry(id, to, amount));
        balances.merge(from, amount.negate(), BigDecimal::add);
        balances.merge(to, amount, BigDecimal::add);
    }

    private static BigDecimal money(BigDecimal v) {
        if (v == null || v.signum() <= 0) throw new IllegalArgumentException("amount must be positive");
        return v.setScale(2); // throws if more than 2 decimal places
    }
}
