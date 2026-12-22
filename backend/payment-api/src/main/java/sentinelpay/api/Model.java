package sentinelpay.api;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

final class Model {
    enum Status { COMPLETED, PENDING_REVIEW, BLOCKED, DECLINED }

    @Entity(name = "User") @Table(name = "app_user")
    static class User implements org.springframework.data.domain.Persistable<String> {
        @Id String username;
        @Transient boolean fresh; // forces INSERT, so save() can never overwrite an existing account
        @Column(name = "password_hash") String passwordHash;
        String role = "CUSTOMER";
        @Column(name = "created_at") Instant createdAt;
        protected User() {}
        User(String username, String passwordHash) {
            this.username = username;
            this.passwordHash = passwordHash;
            this.createdAt = Instant.now();
            this.fresh = true;
        }
        @Override public String getId() { return username; }
        @Override public boolean isNew() { return fresh; }
        @PostPersist @PostLoad void stored() { fresh = false; }
    }

    @Entity(name = "Wallet") @Table(name = "wallet")
    static class Wallet {
        @Id String owner;
        BigDecimal balance;
        protected Wallet() {}
        Wallet(String owner) {
            this.owner = owner;
            this.balance = new BigDecimal("0.00");
        }
    }

    @Entity(name = "Payment") @Table(name = "payment")
    static class Payment {
        @Id String id;
        String payer;
        String payee;
        BigDecimal amount;
        @Enumerated(EnumType.STRING) Status status;
        @Column(name = "idempotency_key") String idempotencyKey;
        @Column(name = "device_id") String deviceId;
        String ip;
        @Column(name = "created_at") Instant createdAt;
        protected Payment() {}
    }

    @Entity(name = "LedgerEntry") @Table(name = "ledger_entry")
    static class LedgerEntry {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
        @Column(name = "transaction_id") String transactionId;
        String account;
        BigDecimal delta;
        @Column(name = "created_at") Instant createdAt;
        protected LedgerEntry() {}
        LedgerEntry(String transactionId, String account, BigDecimal delta) {
            this.transactionId = transactionId;
            this.account = account;
            this.delta = delta;
            this.createdAt = Instant.now();
        }
    }

    @Entity(name = "AuditEvent") @Table(name = "audit_event")
    static class AuditEvent {
        @Id @GeneratedValue(strategy = GenerationType.IDENTITY) Long id;
        @Column(name = "payment_id") String paymentId;
        String analyst;
        String decision;
        String result;
        String reason;
        @Column(name = "created_at") Instant createdAt;
        protected AuditEvent() {}
        AuditEvent(String paymentId, String analyst, String decision, String result, String reason) {
            this.paymentId = paymentId;
            this.analyst = analyst;
            this.decision = decision;
            this.result = result;
            this.reason = reason;
            this.createdAt = Instant.now();
        }
    }
}
