package com.clarity.financial.dto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Response DTO for GET /dashboard.
 *
 * <p>
 * All monetary amounts are in IDR (BigDecimal to avoid floating-point errors).
 * The frontend formats them as "Rp X.XXX".
 * </p>
 *
 * <p>
 * savingsRate is a value from 0.0 to 1.0 (multiply by 100 for %).
 * It is null if income is zero (no division by zero).
 * </p>
 */
public record DashboardSummary(

        /** Sum of all account balances (from AccountBalanceProjection). */
        BigDecimal totalBalance,

        /** Total income this calendar month. */
        BigDecimal monthIncome,

        /** Total expense this calendar month (positive value). */
        BigDecimal monthExpense,

        /**
         * Savings rate = (income - expense) / income.
         * Null if income == 0 to avoid division by zero.
         */
        BigDecimal savingsRate,

        /** Top-5 categories by spend this month. */
        List<CategorySpend> categoryBreakdown,

        /**
         * Budget progress per active category (0–100 %). Excludes categories with no
         * budget.
         */
        List<BudgetProgress> budgetProgress

) {

    /** Category spend entry for the breakdown chart. */
    public record CategorySpend(
            String categoryId,
            String name,
            String icon,
            String color,
            BigDecimal amount) {
    }

    /** Budget progress entry per category. */
    public record BudgetProgress(
            String categoryId,
            String name,
            String icon,
            BigDecimal spent,
            BigDecimal budget,
            /** 0–100, capped at 100 even if overspent. */
            int percentUsed) {
    }
}
