package com.clarity.financial.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Request DTO for PUT /transactions/{id}.
 *
 * <p>
 * Contains the corrected values for the transaction. The edit service
 * will soft-delete the original and create a new transaction + ledger
 * entries with these values.
 * </p>
 */
public record EditTransactionRequest(

        @NotNull UUID accountId,

        @NotNull UUID categoryId,

        @NotNull @DecimalMin(value = "0.01", message = "Amount must be greater than zero") BigDecimal amount,

        String description,

        @NotBlank String transactionType

) {
    /**
     * Normalizes transactionType to EXPENSE if blank/null.
     */
    public String effectiveTransactionType() {
        return (transactionType == null || transactionType.isBlank())
                ? "EXPENSE"
                : transactionType.toUpperCase();
    }
}
