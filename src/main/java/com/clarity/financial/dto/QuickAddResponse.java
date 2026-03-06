package com.clarity.financial.dto;

import java.math.BigDecimal;

/**
 * Response DTO for Quick Add endpoint.
 *
 * <p>
 * Returns ONLY the three fields the Fast Add UI needs for instant
 * feedback. Does NOT return the full transaction or transaction list –
 * that would violate Tier-1 performance constraints.
 * </p>
 *
 * @param updatedBalance the account's new balance after the transaction
 * @param streak         the household's current activity streak (from retention
 *                       state)
 * @param todayNet       net spending/income for today (for the "today" summary
 *                       widget)
 */
public record QuickAddResponse(
        BigDecimal updatedBalance,
        int streak,
        BigDecimal todayNet) {
}
