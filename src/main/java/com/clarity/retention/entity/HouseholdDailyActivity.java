package com.clarity.retention.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Raw activity signal: was there at least one transaction for this
 * household on this calendar date?
 *
 * <h3>Role in the Retention Engine</h3>
 * 
 * <pre>
 *   Quick Add Commit   →  async UPSERT  →  household_daily_activity
 *                                                   ↓
 *   Nightly 00:05      →  RetentionScheduler reads  ↓
 *                                                   ↓
 *                         updates household_retention_state
 * </pre>
 *
 * <h3>Why Immutable Entity Pattern?</h3>
 * <p>
 * The {@code transactionCount} is incremented by a native UPSERT —
 * never via JPA entity lifecycle. This entity is effectively append-only
 * from JPA's perspective. The UPSERT is executed directly by the repository.
 * </p>
 */
@Entity
@Table(name = "household_daily_activity", uniqueConstraints = @UniqueConstraint(name = "uq_household_daily_activity", columnNames = {
        "household_id", "activity_date" }))
public class HouseholdDailyActivity {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "household_id", nullable = false, updatable = false)
    private UUID householdId;

    @Column(name = "activity_date", nullable = false, updatable = false)
    private LocalDate activityDate;

    @Column(name = "transaction_count", nullable = false)
    private int transactionCount = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    // ── Getters ─────────────────────────────────────────────

    public UUID getId() {
        return id;
    }

    public UUID getHouseholdId() {
        return householdId;
    }

    public LocalDate getActivityDate() {
        return activityDate;
    }

    public int getTransactionCount() {
        return transactionCount;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    // ── Factory ─────────────────────────────────────────────

    public static HouseholdDailyActivity forToday(UUID householdId) {
        HouseholdDailyActivity activity = new HouseholdDailyActivity();
        activity.householdId = householdId;
        activity.activityDate = LocalDate.now(java.time.ZoneOffset.UTC);
        return activity;
    }
}
