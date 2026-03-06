/**
 * Projection module – Pre-computed balance and summary projections.
 *
 * <p>
 * Maintains {@code account_balance_projection} with optimistic locking,
 * updated atomically in the same transaction as ledger inserts.
 * Weekly/monthly summaries are computed by scheduled nightly jobs.
 * </p>
 */
package com.clarity.projection;
