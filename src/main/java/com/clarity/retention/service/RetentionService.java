package com.clarity.retention.service;

import com.clarity.retention.entity.HouseholdDailyActivity;
import com.clarity.retention.entity.HouseholdRetentionState;
import com.clarity.retention.entity.HouseholdRetentionState.RetentionState;
import com.clarity.retention.repository.HouseholdDailyActivityRepository;
import com.clarity.retention.repository.HouseholdRetentionStateRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

/**
 * Behavioral retention engine.
 *
 * <h3>Decoupling from Financial Core</h3>
 * <p>
 * This service has <strong>zero dependency</strong> on any financial domain
 * class ({@code Transaction}, {@code LedgerEntry}, etc.). It only reads from
 * {@code household_daily_activity} — a signal table that the Quick Add service
 * populates asynchronously <em>after</em> the financial DB commit succeeds.
 * </p>
 *
 * <h3>Consistency Model: Eventual (Intentional)</h3>
 * <p>
 * The streak/state visible to the user is at most ~5 minutes stale (async
 * UPSERT
 * runs immediately after commit) or at most 24 hours stale (nightly
 * reconciliation).
 * This is a deliberate tradeoff:
 * </p>
 * <ul>
 * <li>Financial data (balance, ledger) → STRONG consistency (REPEATABLE_READ
 * tx)</li>
 * <li>Behavioral data (streak, state) → EVENTUAL consistency (async,
 * best-effort)</li>
 * </ul>
 * <p>
 * If the async UPSERT fails (network blip, thread pool exhaustion), the
 * financial
 * transaction is NOT affected. The nightly scheduler will reconcile by morning.
 * </p>
 *
 * <h3>State Machine</h3>
 * 
 * <pre>
 *   inactivity_days == 0   →  DAILY_ACTIVE
 *   inactivity_days 1-2    →  MILDLY_INACTIVE
 *   inactivity_days >= 3   →  AT_RISK
 * </pre>
 */
@Service
public class RetentionService {

    private static final Logger log = LoggerFactory.getLogger(RetentionService.class);

    private final HouseholdDailyActivityRepository dailyActivityRepository;
    private final HouseholdRetentionStateRepository retentionStateRepository;

    public RetentionService(
            HouseholdDailyActivityRepository dailyActivityRepository,
            HouseholdRetentionStateRepository retentionStateRepository) {
        this.dailyActivityRepository = dailyActivityRepository;
        this.retentionStateRepository = retentionStateRepository;
    }

    // ─────────────────────────────────────────────────────────────
    // ASYNC UPSERT – Called after every successful Quick Add commit
    // ─────────────────────────────────────────────────────────────

    /**
     * Records today's activity for a household asynchronously.
     *
     * <p>
     * This method is annotated {@code @Async} and runs in a separate
     * thread pool. It is called from {@code QuickTransactionService.execute()}
     * AFTER the financial transaction has committed. This guarantees:
     * </p>
     * <ol>
     * <li>Financial integrity: if this method fails, the transaction is
     * already committed. The balance and ledger are intact.</li>
     * <li>No performance impact on Tier-1: the Quick Add response returns
     * before this method completes.</li>
     * </ol>
     *
     * <p>
     * Runs in its own NEW transaction so it doesn't participate in the
     * caller's (already committed) transaction context.
     * </p>
     *
     * @param householdId the household to record activity for
     */
    @Async
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordDailyActivity(UUID householdId) {
        try {
            LocalDate today = LocalDate.now(ZoneOffset.UTC);
            dailyActivityRepository.upsertTodayActivity(householdId, today);
            log.debug("Daily activity recorded async: household={}, date={}", householdId, today);

            // ── CLAR-103: Recompute streak from TODAY ─────────────
            // Anchor from today (not yesterday) so the streak is ≥ 1
            // immediately after a successful Quick Add.
            recomputeStreakFromToday(householdId, today);

        } catch (Exception e) {
            // Best-effort: log the failure but do NOT propagate.
            // The nightly scheduler will reconcile any missed days.
            log.warn("Async daily activity UPSERT failed (non-fatal): household={}, error={}",
                    householdId, e.getMessage());
        }
    }

    /**
     * CLAR-103: Recompute streak anchored from today.
     *
     * <p>
     * Called immediately after the daily activity UPSERT so the user sees
     * an accurate streak count on the activity page without waiting for
     * the nightly scheduler.
     * </p>
     *
     * <p>
     * Key invariant: <strong>if the user logged today, streak ≥ 1.</strong>
     * </p>
     */
    private void recomputeStreakFromToday(UUID householdId, LocalDate today) {
        int streak = countConsecutiveStreak(householdId, today);

        HouseholdRetentionState state = retentionStateRepository
                .findByHouseholdId(householdId)
                .orElseGet(() -> {
                    HouseholdRetentionState s = new HouseholdRetentionState();
                    s.setHouseholdId(householdId);
                    return s;
                });

        Instant now = Instant.now();
        updateState(state, RetentionState.DAILY_ACTIVE, streak, today, now);

        log.debug("CLAR-103 streak recomputed: household={}, streak={}", householdId, streak);
    }

    // ─────────────────────────────────────────────────────────────
    // NIGHTLY RECONCILIATION – Called by RetentionScheduler
    // ─────────────────────────────────────────────────────────────

    /**
     * Nightly reconciliation: recalculates retention state for all households.
     *
     * <p>
     * Runs inside a separate READ COMMITTED transaction (no point in
     * REPEATABLE_READ here — we're not doing concurrent writes to the same
     * rows).
     * </p>
     *
     * <p>
     * Algorithm per household:
     * </p>
     * <ol>
     * <li>Was there activity yesterday? → determine inactivity_days</li>
     * <li>If active yesterday → increment streak, count consecutive days back</li>
     * <li>If not active → reset streak, compute inactivity_days</li>
     * <li>Map inactivity_days → RetentionState (state machine)</li>
     * <li>UPSERT household_retention_state</li>
     * </ol>
     */
    @Transactional
    public void recalculateAll() {
        LocalDate yesterday = LocalDate.now(ZoneOffset.UTC).minusDays(1);
        Instant now = Instant.now();

        List<HouseholdRetentionState> allStates = retentionStateRepository.findAll();
        log.info("Retention recalculation started: {} households", allStates.size());

        int updated = 0;
        for (HouseholdRetentionState state : allStates) {
            try {
                recalculateForHousehold(state, yesterday, now);
                updated++;
            } catch (Exception e) {
                // Isolate per-household failures: one bad household doesn't stop others
                log.error("Retention recalculation failed for household={}: {}",
                        state.getHouseholdId(), e.getMessage());
            }
        }

        log.info("Retention recalculation complete: {}/{} households updated", updated, allStates.size());
    }

    // ─────────────────────────────────────────────────────────────
    // Private Helpers
    // ─────────────────────────────────────────────────────────────

    private void recalculateForHousehold(
            HouseholdRetentionState state,
            LocalDate yesterday,
            Instant now) {

        UUID householdId = state.getHouseholdId();

        // Step 1: Was there activity yesterday?
        boolean activeYesterday = dailyActivityRepository
                .existsByHouseholdIdAndActivityDate(householdId, yesterday);

        if (activeYesterday) {
            // Count consecutive active days going back from yesterday
            int streak = countConsecutiveStreak(householdId, yesterday);
            RetentionState newState = RetentionState.DAILY_ACTIVE;

            updateState(state, newState, streak, yesterday, now);
        } else {
            // Household was inactive yesterday
            LocalDate lastActiveDate = state.getLastActiveDate();
            int inactivityDays;

            if (lastActiveDate == null) {
                inactivityDays = Integer.MAX_VALUE;
            } else {
                inactivityDays = (int) (yesterday.toEpochDay() - lastActiveDate.toEpochDay());
            }

            // State machine transition
            // DAILY_ACTIVE: inactivity == 0 (handled above)
            // MILDLY_INACTIVE: 1–2 days inactive
            // AT_RISK: 3+ days inactive
            RetentionState newState;
            if (inactivityDays <= 2) {
                newState = RetentionState.MILDLY_INACTIVE;
            } else {
                newState = RetentionState.AT_RISK;
            }

            // Streak resets to 0 on any inactivity
            boolean stateChanged = state.getState() != newState;
            state.setState(newState);
            state.setCurrentStreak(0);
            state.setComputedAt(now);
            if (stateChanged) {
                state.setStateChangedAt(now);
            }

            retentionStateRepository.save(state);

            log.debug("Retention → {}: household={}, inactivityDays={}",
                    newState, householdId, inactivityDays);
        }
    }

    /**
     * Counts consecutive active days going backwards from {@code anchor}.
     * Looks back up to 365 days (reasonable cap to prevent unbounded queries).
     */
    private int countConsecutiveStreak(UUID householdId, LocalDate anchor) {
        LocalDate from = anchor.minusDays(365);
        List<HouseholdDailyActivity> history = dailyActivityRepository
                .findByHouseholdIdAndDateRange(householdId, from, anchor);

        int streak = 0;
        LocalDate expected = anchor;

        for (HouseholdDailyActivity activity : history) {
            if (activity.getActivityDate().equals(expected)) {
                streak++;
                expected = expected.minusDays(1);
            } else {
                // Gap found — streak breaks here
                break;
            }
        }

        return streak;
    }

    private void updateState(
            HouseholdRetentionState state,
            RetentionState newState,
            int streak,
            LocalDate activeDate,
            Instant now) {

        boolean stateChanged = state.getState() != newState;
        state.setState(newState);
        state.setCurrentStreak(streak);
        state.setLastActiveDate(activeDate);
        state.setLongestStreak(Math.max(state.getLongestStreak(), streak));
        state.setComputedAt(now);
        if (stateChanged) {
            state.setStateChangedAt(now);
        }

        retentionStateRepository.save(state);

        log.debug("Retention → {}: household={}, streak={}",
                newState, state.getHouseholdId(), streak);
    }
}
