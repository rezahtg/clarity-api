package com.clarity.financial.dto;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * Flat DTO for a single transaction in the history list.
 *
 * <p>
 * All entity relationships are resolved to plain strings to
 * prevent JPA entity leaking into the API response. The frontend
 * receives only what it needs to render a single list row:
 * amount, type, date, category info, account name, note.
 * </p>
 */
public record TransactionItem(

                /** Transaction UUID (needed for edit navigation). */
                String id,

                /** Positive amount in IDR. */
                BigDecimal amount,

                /** EXPENSE or INCOME. */
                String transactionType,

                /** ISO-8601 timestamp. */
                Instant transactionDate,

                /** Optional user note. */
                String description,

                /** Resolved category name. */
                String categoryName,

                /** Category UUID (needed for edit form prefill). */
                String categoryId,

                /** Category icon (letter marker, not emoji). */
                String categoryIcon,

                /** Category hex color (e.g. #EF4444). */
                String categoryColor,

                /** Resolved account name. */
                String accountName,

                /** Account UUID (needed for edit form prefill). */
                String accountId,

                /** Display name of the user who recorded this. */
                String recordedByName

) {
}
