-- ============================================================
-- V14: Add soft-delete columns to transactions for edit flow
-- ============================================================
-- CLAR-105: Ledger-safe edits use soft-delete + reversal.
-- Original transactions are marked as deleted, and a new
-- corrected transaction replaces them. The ledger entries
-- for the original transaction remain immutable.
-- ============================================================

ALTER TABLE transactions
    ADD COLUMN is_deleted BOOLEAN NOT NULL DEFAULT false;

ALTER TABLE transactions
    ADD COLUMN replaced_by UUID REFERENCES transactions(id);

CREATE INDEX idx_transactions_not_deleted
    ON transactions (household_id, transaction_date DESC)
    WHERE is_deleted = false;

COMMENT ON COLUMN transactions.is_deleted
    IS 'Soft-delete flag. True = logically deleted via edit reversal.';
COMMENT ON COLUMN transactions.replaced_by
    IS 'Points to the corrected replacement transaction (null if not edited).';
