package com.clarity.projection.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Pre-computed account balance projection.
 *
 * <p>
 * This is the <strong>single source of truth</strong> for account balances.
 * Dashboard UIs read directly from this table – they NEVER compute balances
 * dynamically via {@code SUM(ledger_entries)}. That would violate the
 * Gatekeeper Rule and degrade Tier-1 route performance.
 * </p>
 *
 * <h3>Optimistic Locking with {@code @Version}</h3>
 * <p>
 * The {@code version} column prevents lost-update races. When two
 * concurrent expense submissions target the same account:
 * </p>
 * <ol>
 * <li>Thread A reads projection (version = 5, balance = 100,000)</li>
 * <li>Thread B reads projection (version = 5, balance = 100,000)</li>
 * <li>Thread A writes: balance = 80,000, version = 6 → SUCCESS</li>
 * <li>Thread B writes: balance = 90,000, version = 6 → FAILS with
 * {@code OptimisticLockingFailureException} because version is now 6,
 * not 5. The service retries or returns "Account updated. Please retry."</li>
 * </ol>
 *
 * <h3>Atomic Update Pattern</h3>
 * <p>
 * The balance is updated via a custom {@code @Modifying} query:
 * {@code UPDATE ... SET balance = balance + :delta, version = version + 1
 * WHERE id = :id AND version = :currentVersion}. This runs in the
 * <strong>same DB transaction</strong> as the ledger insert, ensuring
 * ACID consistency between the immutable ledger and the mutable projection.
 * </p>
 *
 * <p>
 * This entity does NOT extend {@code BaseEntity} because it has a different
 * lifecycle – no {@code updated_at} auto-management, and the {@code @Version}
 * field handles concurrency control instead.
 * </p>
 */
@Entity
@Table(name = "account_balance_projection")
public class AccountBalanceProjection {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "account_id", nullable = false, unique = true, updatable = false)
    private UUID accountId;

    @Column(name = "household_id", nullable = false, updatable = false)
    private UUID householdId;

    /**
     * Current account balance. Updated atomically via the custom
     * {@code @Modifying} query in the repository – never set directly
     * from the entity in production code.
     */
    @Column(name = "balance", nullable = false, precision = 18, scale = 2)
    private BigDecimal balance = BigDecimal.ZERO;

    @Column(name = "last_updated_at", nullable = false)
    private Instant lastUpdatedAt;

    /**
     * Optimistic lock version. Incremented on every balance update.
     * JPA will include {@code WHERE version = ?} in every UPDATE statement,
     * causing concurrent updates to fail fast rather than silently corrupt data.
     */
    @Version
    @Column(name = "version", nullable = false)
    private Long version;

    @PrePersist
    protected void onCreate() {
        this.lastUpdatedAt = Instant.now();
    }

    // ── Factory Method ──────────────────────────────────────

    /**
     * Creates a new projection for an account with zero balance.
     * Called when a new account is created.
     */
    public static AccountBalanceProjection createForAccount(UUID accountId, UUID householdId) {
        AccountBalanceProjection projection = new AccountBalanceProjection();
        projection.accountId = accountId;
        projection.householdId = householdId;
        projection.balance = BigDecimal.ZERO;
        projection.lastUpdatedAt = Instant.now();
        return projection;
    }

    // ── Getters ─────────────────────────────────────────────

    public UUID getId() {
        return id;
    }

    public UUID getAccountId() {
        return accountId;
    }

    public UUID getHouseholdId() {
        return householdId;
    }

    public BigDecimal getBalance() {
        return balance;
    }

    public Instant getLastUpdatedAt() {
        return lastUpdatedAt;
    }

    public Long getVersion() {
        return version;
    }

    // ── Limited Setters (only for balance recalculation) ────

    public void setBalance(BigDecimal balance) {
        this.balance = balance;
    }

    public void setLastUpdatedAt(Instant lastUpdatedAt) {
        this.lastUpdatedAt = lastUpdatedAt;
    }
}
