-- ============================================================
-- V11: backfill missing columns in household_daily_activity
-- ============================================================
-- The table was originally created by an earlier migration run
-- before the updated_at column was defined in the entity.
-- V9's CREATE TABLE IF NOT EXISTS skipped the full DDL, so these
-- columns were never created on existing instances.
-- ADD COLUMN IF NOT EXISTS is idempotent and safe to re-run.
-- ============================================================

ALTER TABLE household_daily_activity
    ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
