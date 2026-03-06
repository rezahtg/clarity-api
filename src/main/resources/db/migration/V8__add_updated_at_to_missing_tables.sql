-- ============================================================
-- V8: Add missing updated_at column to transactions and
--     household_retention_state tables.
-- ============================================================
-- BaseEntity declares updated_at for all JPA entities.
-- These two tables were created without it, causing
-- Hibernate schema-validation to fail on startup.
-- ============================================================

-- ── Transactions ─────────────────────────────────────────────
ALTER TABLE transactions
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

-- ── Household Retention State ─────────────────────────────────
ALTER TABLE household_retention_state
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
