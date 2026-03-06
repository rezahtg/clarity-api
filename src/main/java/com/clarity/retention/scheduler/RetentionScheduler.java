package com.clarity.retention.scheduler;

import com.clarity.retention.service.RetentionService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Nightly scheduler for the behavioral retention engine.
 *
 * <h3>Why 00:05 (not 00:00)?</h3>
 * <p>
 * The cron is {@code 0 5 0 * * *} — runs at 00:05 UTC daily. The 5-minute
 * offset from midnight gives the last-minute Quick Add submissions from any
 * timezone a buffer to complete and propagate to
 * {@code household_daily_activity}
 * before the nightly reconciliation reads from it.
 * </p>
 *
 * <h3>Isolation from Financial Core</h3>
 * <p>
 * This scheduler has zero knowledge of financial tables. It only reads
 * {@code household_daily_activity} (written by the async UPSERT) and updates
 * {@code household_retention_state}. Financial tables are never touched.
 * </p>
 *
 * <h3>Failure Handling</h3>
 * <p>
 * If the scheduler throws, Spring logs the exception and the next scheduled
 * invocation runs normally. There is no circuit breaker here because:
 * </p>
 * <ul>
 * <li>A missed nightly run causes at most 24 hours of stale streak data.</li>
 * <li>The async UPSERT from Quick Add keeps data near-real-time anyway.</li>
 * </ul>
 */
@Component
public class RetentionScheduler {

    private static final Logger log = LoggerFactory.getLogger(RetentionScheduler.class);

    private final RetentionService retentionService;

    public RetentionScheduler(RetentionService retentionService) {
        this.retentionService = retentionService;
    }

    /**
     * Nightly reconciliation at 00:05 UTC.
     *
     * <p>
     * Cron format: {@code second minute hour day-of-month month day-of-week}
     * </p>
     * <ul>
     * <li>{@code 0 5 0 * * *} = every day at 00:05:00 UTC</li>
     * </ul>
     */
    @Scheduled(cron = "0 5 0 * * *", zone = "UTC")
    public void runNightlyRetentionRecalculation() {
        log.info("Retention nightly run starting at {}", java.time.Instant.now());
        try {
            retentionService.recalculateAll();
            log.info("Retention nightly run completed successfully");
        } catch (Exception e) {
            // Log but don't swallow — Spring's scheduler will log it too.
            // This catch ensures any per-run context is logged before propagation.
            log.error("Retention nightly run failed: {}", e.getMessage(), e);
            throw e;
        }
    }
}
