-- ============================================================
-- V7: Add SYSTEM account type for double-entry counterparty
-- ============================================================
-- In double-entry bookkeeping, every transaction needs two sides.
-- For an EXPENSE from "Cash", the counterparty is a system-level
-- equity/expense tracking account. Each household gets one
-- auto-created SYSTEM account to serve as this counterparty.
--
-- SYSTEM accounts are invisible to users in the UI – they exist
-- solely for accounting correctness.
-- ============================================================

-- Drop and recreate the CHECK constraint to include SYSTEM type.
ALTER TABLE accounts DROP CONSTRAINT IF EXISTS accounts_account_type_check;
ALTER TABLE accounts ADD CONSTRAINT accounts_account_type_check
    CHECK (account_type IN ('CASH', 'BANK', 'CREDIT_CARD', 'E_WALLET', 'SYSTEM'));

COMMENT ON CONSTRAINT accounts_account_type_check ON accounts
    IS 'Allowed account types. SYSTEM is for internal double-entry counterparty accounts.';
