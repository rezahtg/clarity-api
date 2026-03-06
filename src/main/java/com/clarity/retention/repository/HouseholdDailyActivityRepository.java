package com.clarity.retention.repository;

import com.clarity.retention.entity.HouseholdDailyActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/**
 * Repository for {@link HouseholdDailyActivity}.
 *
 * <h3>Key Design: Native UPSERT for Thread Safety</h3>
 * <p>
 * The {@code upsertTodayActivity} method uses a native PostgreSQL UPSERT
 * ({@code INSERT ... ON CONFLICT DO UPDATE}). This is the only correct way
 * to handle concurrent Quick Add submissions from both household members:
 * </p>
 * <ul>
 * <li>If no row exists → INSERT (first activity today)</li>
 * <li>If row exists → INCREMENT transaction_count atomically</li>
 * </ul>
 * <p>
 * A naive JPA findOrCreate pattern would create a race condition where both
 * users could insert simultaneously (violating the UNIQUE constraint) or
 * miss each other's count. The native UPSERT is atomic at the DB level.
 * </p>
 */
@Repository
public interface HouseholdDailyActivityRepository extends JpaRepository<HouseholdDailyActivity, UUID> {

    /**
     * Atomically records activity for a household today.
     *
     * <p>
     * If a row already exists for (householdId, today), increments
     * transaction_count. This is safe for concurrent calls from both
     * household members simultaneously.
     * </p>
     *
     * <p>
     * <strong>Called from:</strong> {@code RetentionService.recordDailyActivity()}
     * via an async {@code @Async} method — NOT inside the financial transaction.
     * </p>
     *
     * @param householdId the household UUID
     * @param today       today's date (UTC)
     */
    @Modifying
    @Query(value = """
            INSERT INTO household_daily_activity
                (id, household_id, activity_date, transaction_count, created_at, updated_at)
            VALUES
                (gen_random_uuid(), :householdId, :today, 1, now(), now())
            ON CONFLICT (household_id, activity_date)
            DO UPDATE SET
                transaction_count = household_daily_activity.transaction_count + 1,
                updated_at        = now()
            """, nativeQuery = true)
    void upsertTodayActivity(
            @Param("householdId") UUID householdId,
            @Param("today") LocalDate today);

    /**
     * Loads activity records for a household within a date range.
     * Used by RetentionService to count consecutive active days.
     *
     * @param householdId the household UUID
     * @param fromDate    start of range (inclusive)
     * @param toDate      end of range (inclusive)
     * @return list of activity records ordered by date descending
     */
    @Query("""
            SELECT h FROM HouseholdDailyActivity h
            WHERE h.householdId = :householdId
              AND h.activityDate BETWEEN :fromDate AND :toDate
            ORDER BY h.activityDate DESC
            """)
    List<HouseholdDailyActivity> findByHouseholdIdAndDateRange(
            @Param("householdId") UUID householdId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate);

    /**
     * Checks if a household had activity on a specific date.
     * Used by RetentionService to determine "was there activity yesterday?".
     */
    boolean existsByHouseholdIdAndActivityDate(UUID householdId, LocalDate activityDate);
}
