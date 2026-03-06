package com.clarity.financial.dto;

import java.time.LocalDate;

/**
 * Response DTO for GET /activity.
 *
 * <p>
 * The frontend uses {@code retentionState} to choose which banner to render:
 * <ul>
 * <li>DAILY_ACTIVE → "Logged today 👍 — {streak} day streak!"</li>
 * <li>MILDLY_INACTIVE → "Life gets busy. Let's reset 🌱"</li>
 * <li>AT_RISK → "It's been a while 💛 — no pressure"</li>
 * </ul>
 * </p>
 */
public record ActivitySummary(

                /** Current state: DAILY_ACTIVE | MILDLY_INACTIVE | AT_RISK */
                String retentionState,

                /** Number of consecutive days with at least one transaction. */
                int currentStreak,

                /** All-time longest streak. */
                int longestStreak,

                /**
                 * Date of the last transaction (ISO-8601 date string). Null if no transactions
                 * yet.
                 */
                LocalDate lastActiveDate,

                /** True if at least one transaction was recorded today (UTC). */
                boolean loggedToday,

                /**
                 * Activity pattern for the last 7 days (index 0 = today, 6 = 6 days ago).
                 * true = at least one transaction that day, false = no activity.
                 */
                boolean[] last7Days,

                /**
                 * CLAR-202: Number of active users in the household.
                 * Frontend shows "Added by {name}" label only when memberCount >= 2.
                 */
                int memberCount

) {
}
