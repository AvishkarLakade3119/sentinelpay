package sentinelpay;
import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.util.concurrent.*;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;
import sentinelpay.PaymentService.Status;

class PaymentServiceTest {
    static final RiskScorer.Signals S = new RiskScorer.Signals(false, false, 0, 100);
    static BigDecimal m(String v) { return new BigDecimal(v); }
    static PaymentService funded(RiskScorer scorer) {
        var p = new PaymentService(scorer);
        p.fundDemo("a", m("1000"));
        return p;
    }
    static PaymentService approving() { return funded((i, a, s) -> Decision.APPROVE); }

    @Test void sameKeyChargesOnce() {
        var p = approving();
        assertEquals(p.pay("k", "a", "b", m("100"), S), p.pay("k", "a", "b", m("100.00"), S));
        assertEquals(m("900.00"), p.balance("a"));
    }
    @Test void sameKeyDifferentBodyRejected() {
        var p = approving();
        p.pay("k", "a", "b", m("100"), S);
        assertThrows(PaymentService.KeyReused.class, () -> p.pay("k", "a", "b", m("101"), S));
    }
    @Test void concurrentPaymentsCannotOverspend() throws Exception {
        var p = approving();
        try (var pool = Executors.newFixedThreadPool(8)) {
            var jobs = IntStream.range(0, 50).<Callable<Status>>mapToObj(
                    i -> () -> p.pay("k" + i, "a", "b", m("100"), S).status()).toList();
            long done = 0;
            for (var f : pool.invokeAll(jobs)) if (f.get() == Status.COMPLETED) done++;
            assertEquals(10, done);
        }
        assertEquals(m("0.00"), p.balance("a"));
    }
    @Test void scorerFailureHoldsPayment() {
        var p = funded((i, a, s) -> { throw new java.io.IOException("down"); });
        assertEquals(Status.PENDING_REVIEW, p.pay("k", "a", "b", m("10"), S).status());
        assertEquals(m("1000.00"), p.balance("a"));
    }
    @Test void reviewApprovesOnlyOnce() {
        var p = funded((i, a, s) -> Decision.REVIEW);
        var held = p.pay("k", "a", "b", m("10"), S);
        assertEquals(Status.COMPLETED, p.review(held.id(), true).status());
        assertThrows(IllegalStateException.class, () -> p.review(held.id(), true));
        assertEquals(m("990.00"), p.balance("a"));
    }
    @Test void ledgerSumsToZero() {
        var p = approving();
        p.pay("k", "a", "b", m("10"), S);
        assertEquals(0, p.ledger().stream().map(PaymentService.Entry::delta)
                .reduce(BigDecimal.ZERO, BigDecimal::add).signum());
    }
    @Test void rejectsBadAmounts() {
        var p = approving();
        assertThrows(IllegalArgumentException.class, () -> p.pay("k", "a", "b", m("-1"), S));
        assertThrows(ArithmeticException.class, () -> p.pay("k", "a", "b", m("1.001"), S));
    }
}
