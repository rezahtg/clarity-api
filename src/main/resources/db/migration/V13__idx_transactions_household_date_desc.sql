-- ============================================================
-- V13: Add DESC index for transaction history listing
-- ============================================================
-- CLAR-104: GET /api/transactions?limit=200 sorts by
-- transaction_date DESC. The existing idx_transactions_household_date
-- is ASC-only; PostgreSQL cannot efficiently reverse-scan a
-- B-tree covering index with multiple columns when only the
-- trailing column needs DESC ordering.
--
-- This index directly supports:
--   SELECT ... WHERE household_id = ? ORDER BY transaction_date DESC
-- ============================================================

CREATE INDEX IF NOT EXISTS idx_transactions_household_date_desc
    ON transactions (household_id, transaction_date DESC);
