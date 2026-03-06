package com.clarity.weekly.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Single payload for GET /weekly-review.
 *
 * <h3>No-Chained-Queries Design</h3>
 * <p>
 * This entire record is built from ONE native SQL query that aggregates
 * transactions, groups by category, and joins the weekly_review_log
 * in one round-trip. The service maps the raw JDBC result to this record.
 * </p>
 *
 * @param weekStartDate   Monday of the current week (UTC)
 * @param loggedDaysCount How many distinct calendar dates had transactions
 * @param missingDays     Days in the week (Mon–Sun) with no transactions
 * @param weeklyTotal     Absolute total of all expenses this week
 * @param weeklyNet       Net (income minus expenses, can be positive)
 * @param topCategories   Top spending categories, sorted by amount desc
 * @param reviewCompleted Has the household completed this week's review?
 */
public record WeeklyReviewResponse(
        LocalDate weekStartDate,
        int loggedDaysCount,
        List<LocalDate> missingDays,
        BigDecimal weeklyTotal,
        BigDecimal weeklyNet,
        List<CategoryBreakdown> topCategories,
        boolean reviewCompleted) {
    /**
     * Category breakdown for the bar chart.
     *
     * @param categoryId   UUID of the category
     * @param categoryName Display name (e.g. "Food")
     * @param amount       Total spent in this category this week
     * @param percentage   Percentage of total weekly spend (0–100)
     * @param color        Optional brand color for the bar (hex string)
     */
    public record CategoryBreakdown(
            String categoryId,
            String categoryName,
            BigDecimal amount,
            int percentage,
            String color) {
    }
}
