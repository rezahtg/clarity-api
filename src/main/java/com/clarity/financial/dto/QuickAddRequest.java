package com.clarity.financial.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request DTO for the Quick Add endpoint ({@code POST /transactions/quick}).
 *
 * <p>
 * Designed for <5 second submission: only the essential fields
 * are required. The frontend auto-generates the idempotency key
 * to prevent double-tap duplicate submissions.
 * </p>
 */
public record QuickAddRequest(

        @NotNull(message = "Account is required") UUID accountId,

        @NotNull(message = "Category is required") UUID categoryId,

        @NotNull(message = "Amount is required") @DecimalMin(value = "0.01", message = "Amount must be positive") BigDecimal amount,

        @Size(max = 255, message = "Description too long") String description,

        /** Defaults to EXPENSE if not provided (most common Quick Add use case). */
        String transactionType,

        @NotBlank(message = "Idempotency key is required") @Size(max = 64, message = "Idempotency key too long") String idempotencyKey

) {
    /**
     * Returns the transaction type, defaulting to "EXPENSE" if not provided.
     */
    public String effectiveTransactionType() {
        return (transactionType == null || transactionType.isBlank())
                ? "EXPENSE"
                : transactionType.toUpperCase();
    }
}
