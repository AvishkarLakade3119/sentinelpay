package sentinelpay.api;

import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

final class Repos {
    interface Users extends JpaRepository<Model.User, String> {}

    interface Wallets extends JpaRepository<Model.Wallet, String> {
        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select w from Wallet w where w.owner = :owner")
        Optional<Model.Wallet> lock(@Param("owner") String owner);
    }

    interface Payments extends JpaRepository<Model.Payment, String> {
        Optional<Model.Payment> findByPayerAndIdempotencyKey(String payer, String idempotencyKey);
        Optional<Model.Payment> findFirstByPayerOrderByCreatedAtDesc(String payer);
        List<Model.Payment> findTop50ByPayerOrderByCreatedAtDesc(String payer);
        long countByPayerAndCreatedAtAfter(String payer, Instant after);
        List<Model.Payment> findTop100ByStatusOrderByCreatedAtAsc(Model.Status status);

        @Lock(LockModeType.PESSIMISTIC_WRITE)
        @Query("select p from Payment p where p.id = :id")
        Optional<Model.Payment> lock(@Param("id") String id);
    }

    interface Audit extends JpaRepository<Model.AuditEvent, Long> {
        List<Model.AuditEvent> findTop20ByOrderByCreatedAtDesc();
    }

    interface Ledger extends JpaRepository<Model.LedgerEntry, Long> {}
}
