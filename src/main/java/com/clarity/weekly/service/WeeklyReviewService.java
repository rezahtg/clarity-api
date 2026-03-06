package com.clarity.weekly.service;

import com.clarity.financial.entity.Transaction;
import com.clarity.financial.repository.TransactionRepository;
import com.clarity.weekly.dto.WeeklyReviewResponse;
import com.clarity.weekly.dto.WeeklyReviewResponse.CategoryBreakdown;
import com.clarity.weekly.entity.WeeklyReviewLog;
import com.clarity.weekly.repository.WeeklyReviewLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Weekly Review service.
 *
 * <h3>Single-Query Guarantee</h3>
 * <p>
 * The entire payload is assembled from ONE call to
 * {@link TransactionRepository#findByHouseholdAndDateRange}
 * (which eagerly fetches account + category via JOIN FETCH).
 * All aggregations (total, net, category breakdown, missing days)
 * are done IN-MEMORY over this result set. This avoids:
 * </p>
 * <ul>
 * <li>N+1 queries for category names</li>
 * <li>Separate aggregate queries per category</li>
 * <li>Separate "which days are missing" queries</li>
 * </ul>
 * <p>
 * Weekly data is small (7 days × typically &lt;50 transactions/day per
 * couple), making in-memory aggregation faster than 4–6 separate DB
 * round-trips.
 * </p>
 */
@Service
public class WeeklyReviewService {

    private static final Logger log = LoggerFactory.getLogger(WeeklyReviewService.class);

    private final TransactionRepository transactionRepository;
    private final WeeklyReviewLogRepository reviewLogRepository;

    public WeeklyReviewService(
            TransactionRepository transactionRepository,
            WeeklyReviewLogRepository reviewLogRepository) {
        this.transactionRepository = transactionRepository;
        this.reviewLogRepository = reviewLogRepository;
    }

    /**
     * Builds the weekly review payload for the current week.
     *
     * <p>
     * Executes exactly 2 DB calls:
     * </p>
     * <ol>
     * <li>Transaction JOIN FETCH (transactions + categories) for the week</li>
     * <li>WeeklyReviewLog lookup (has this week been reviewed?)</li>
     * </ol>
     * <p>
     * All aggregations are computed in-memory.
     * </p>
     *
     * @param householdId the household requesting the review
     * @return single complete WeeklyReviewResponse
     */
    @Transactional(readOnly = true)
    public WeeklyReviewResponse getWeeklyReview(UUID householdId) {
        // ── 1. Determine the current week (Mon–Sun, UTC) ────
        LocalDate today = LocalDate.now(ZoneOffset.UTC);
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        LocalDate weekEnd = weekStart.plusDays(6); // Sunday

        Instant startInstant = weekStart.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant endInstant = weekEnd.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();

        // ── 2. SINGLE DB call: fetch all transactions for the week ──
        // JOIN FETCH on account + category prevents any further queries.
        List<Transaction> weekTransactions = transactionRepository
                .findByHouseholdAndDateRange(householdId, startInstant, endInstant, Pageable.unpaged())
                .getContent();

        log.debug("Weekly review: householdId={}, weekStart={}, transactions={}",
                householdId, weekStart, weekTransactions.size());

        // ── 3. In-memory aggregations ───────────────────────

        // Which distinct calendar dates had at least one transaction?
        Set<LocalDate> activeDays = weekTransactions.stream()
                .map(t -> t.getTransactionDate().atZone(ZoneOffset.UTC).toLocalDate())
                .collect(Collectors.toSet());

        // Missing days = all 7 days of the week that are NOT in activeDays
        // and are NOT in the future (no point showing future days as "missing")
        List<LocalDate> missingDays = weekStart.datesUntil(today.plusDays(1))
                .filter(date -> !activeDays.contains(date))
                .sorted()
                .toList();

        int loggedDaysCount = activeDays.size();

        // Weekly totals
        BigDecimal weeklyTotal = BigDecimal.ZERO;
        BigDecimal weeklyNet = BigDecimal.ZERO;

        // Category aggregation: categoryId → {name, color, total}
        Map<String, CategoryAccumulator> categoryMap = new LinkedHashMap<>();

        for (Transaction t : weekTransactions) {
            BigDecimal amount = t.getAmount();
            String catId = t.getCategory().getId().toString();
            String catName = t.getCategory().getName();

            if (t.getTransactionType() == Transaction.TransactionType.EXPENSE) {
                weeklyTotal = weeklyTotal.add(amount);
                weeklyNet = weeklyNet.subtract(amount);
                // Only expense transactions count toward category breakdown
                categoryMap.computeIfAbsent(catId, id -> new CategoryAccumulator(catName))
                        .add(amount);
            } else {
                weeklyNet = weeklyNet.add(amount);
            }
        }

        // Build category breakdown, sorted by amount desc, max 5 categories
        // Capture final copies so they can be used inside the lambda.
        // (weeklyTotal / weeklyNet are mutated in the loop above, so they
        // are NOT effectively final from the compiler's perspective.)
        final BigDecimal finalWeeklyTotal = weeklyTotal;

        List<CategoryBreakdown> topCategories = categoryMap.entrySet().stream()
                .sorted(Map.Entry.<String, CategoryAccumulator>comparingByValue(
                        Comparator.comparing(a -> a.total.negate())))
                .limit(5)
                .map(e -> {
                    int pct = finalWeeklyTotal.compareTo(BigDecimal.ZERO) == 0 ? 0
                            : e.getValue().total
                                    .multiply(BigDecimal.valueOf(100))
                                    .divide(finalWeeklyTotal, 0, RoundingMode.HALF_UP)
                                    .intValue();
                    return new CategoryBreakdown(
                            e.getKey(),
                            e.getValue().name,
                            e.getValue().total,
                            pct,
                            null // color supplied by frontend from its palette
                    );
                })
                .toList();

        // ── 4. Review completed flag (2nd DB call) ──────────
        boolean reviewCompleted = reviewLogRepository
                .findByHouseholdIdAndWeekStartDate(householdId, weekStart)
                .map(WeeklyReviewLog::isReviewCompleted)
                .orElse(false);

        return new WeeklyReviewResponse(
                weekStart,
                loggedDaysCount,
                missingDays,
                weeklyTotal,
                weeklyNet,
                topCategories,
                reviewCompleted);
    }

    /**
     * Marks the weekly review as completed for the current week.
     * UPSERT: creates a new log row if none exists.
     *
     * @param householdId the household completing the review
     */
    @Transactional
    public void completeReview(UUID householdId) {
        LocalDate weekStart = LocalDate.now(ZoneOffset.UTC)
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        WeeklyReviewLog reviewLog = reviewLogRepository
                .findByHouseholdIdAndWeekStartDate(householdId, weekStart)
                .orElseGet(() -> WeeklyReviewLog.createForWeek(householdId, weekStart));

        reviewLog.markCompleted();
        reviewLogRepository.save(reviewLog);

        log.info("Weekly review completed: householdId={}, weekStart={}", householdId, weekStart);
    }

    // ── Private Helpers ──────────────────────────────────────

    /** Mutable accumulator for in-memory category aggregation. */
    private static class CategoryAccumulator {
        final String name;
        BigDecimal total = BigDecimal.ZERO;

        CategoryAccumulator(String name) {
            this.name = name;
        }

        void add(BigDecimal amount) {
            this.total = this.total.add(amount);
        }
    }
}
