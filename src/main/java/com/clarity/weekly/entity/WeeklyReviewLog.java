package com.clarity.weekly.entity;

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
 * Records when a household completes their weekly review.
 * One row per (household_id, week_start_date).
 */
@Entity
@Table(name = "weekly_review_log", uniqueConstraints = @UniqueConstraint(name = "uq_weekly_review_log", columnNames = {
        "household_id", "week_start_date" }))
public class WeeklyReviewLog {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "household_id", nullable = false, updatable = false)
    private UUID householdId;

    @Column(name = "week_start_date", nullable = false, updatable = false)
    private LocalDate weekStartDate;

    @Column(name = "review_completed", nullable = false)
    private boolean reviewCompleted = false;

    @Column(name = "completed_at")
    private Instant completedAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    // ── Factory ─────────────────────────────────────────────

    public static WeeklyReviewLog createForWeek(UUID householdId, LocalDate weekStart) {
        WeeklyReviewLog log = new WeeklyReviewLog();
        log.householdId = householdId;
        log.weekStartDate = weekStart;
        return log;
    }

    // ── Getters & Setters ────────────────────────────────────

    public UUID getId() {
        return id;
    }

    public UUID getHouseholdId() {
        return householdId;
    }

    public LocalDate getWeekStartDate() {
        return weekStartDate;
    }

    public boolean isReviewCompleted() {
        return reviewCompleted;
    }

    public void markCompleted() {
        this.reviewCompleted = true;
        this.completedAt = Instant.now();
        this.updatedAt = Instant.now();
    }
}
