package sentinelpay;
import java.math.BigDecimal;
public interface RiskScorer {
    Decision score(String transactionId, BigDecimal amount, Signals signals) throws Exception;
    record Signals(boolean deviceChanged, boolean ipChanged, int velocity, int accountAgeDays) {}
}
