package com.clarity.retention.entity;

import com.clarity.common.entity.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/**
 * Behavioral retention state machine for a household.
 *
 * <p>
 * One row per household (singleton). Updated by the nightly retention
 * job, never computed dynamically on read. The Quick Add response reads
 * the {@code currentStreak} from this table for instant feedback.
 * </p>
 *
 * <h3>State Machine</h3>
 * <ul>
 * <li>{@code DAILY_ACTIVE} – household logged something today (streak ≥ 1)</li>
 * <li>{@code MILDLY_INACTIVE} – no activity for 3–7 days</li>
 * <li>{@code AT_RISK} – no activity for 7+ days</li>
 * </ul>
 */
@Entity
@Table(name = "household_retention_state")
public class HouseholdRetentionState extends BaseEntity {

    @Column(name = "household_id", nullable = false, unique = true)
    private UUID householdId;

    @Enumerated(EnumType.STRING)
    @Column(name = "state", nullable = false, length = 20)
    private RetentionState state = RetentionState.DAILY_ACTIVE;

    @Column(name = "current_streak", nullable = false)
    private int currentStreak = 0;

    @Column(name = "longest_streak", nullable = false)
    private int longestStreak = 0;

    @Column(name = "last_active_date")
    private LocalDate lastActiveDate;

    @Column(name = "state_changed_at", nullable = false)
    private Instant stateChangedAt = Instant.now();

    @Column(name = "computed_at", nullable = false)
    private Instant computedAt = Instant.now();

    // ── Retention State Enum ────────────────────────────────

    public enum RetentionState {
        DAILY_ACTIVE, MILDLY_INACTIVE, AT_RISK
    }

    // ── Getters & Setters ───────────────────────────────────

    public UUID getHouseholdId() {
        return householdId;
    }

    public void setHouseholdId(UUID householdId) {
        this.householdId = householdId;
    }

    public RetentionState getState() {
        return state;
    }

    public void setState(RetentionState state) {
        this.state = state;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public void setCurrentStreak(int currentStreak) {
        this.currentStreak = currentStreak;
    }

    public int getLongestStreak() {
        return longestStreak;
    }

    public void setLongestStreak(int longestStreak) {
        this.longestStreak = longestStreak;
    }

    public LocalDate getLastActiveDate() {
        return lastActiveDate;
    }

    public void setLastActiveDate(LocalDate lastActiveDate) {
        this.lastActiveDate = lastActiveDate;
    }

    public Instant getStateChangedAt() {
        return stateChangedAt;
    }

    public void setStateChangedAt(Instant stateChangedAt) {
        this.stateChangedAt = stateChangedAt;
    }

    public Instant getComputedAt() {
        return computedAt;
    }

    public void setComputedAt(Instant computedAt) {
        this.computedAt = computedAt;
    }
}
