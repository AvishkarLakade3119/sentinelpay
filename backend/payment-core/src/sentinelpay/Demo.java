package sentinelpay;
import java.math.BigDecimal;

public final class Demo {
    public static void main(String[] args) {
        var svc = new PaymentService(new HttpRiskScorer(
                System.getenv().getOrDefault("FRAUD_URL", "http://127.0.0.1:8000"), System.getenv("SERVICE_TOKEN")));
        svc.fundDemo("alice", new BigDecimal("200000"));
        var normal = new RiskScorer.Signals(false, false, 0, 900);
        var risky = new RiskScorer.Signals(true, true, 9, 2);
        System.out.println(svc.pay("k1", "alice", "shop", new BigDecimal("500"), normal));
        System.out.println(svc.pay("k1", "alice", "shop", new BigDecimal("500"), normal));
        System.out.println(svc.pay("k2", "alice", "shop", new BigDecimal("90000"), risky));
        System.out.println("alice balance: " + svc.balance("alice"));
    }
}
