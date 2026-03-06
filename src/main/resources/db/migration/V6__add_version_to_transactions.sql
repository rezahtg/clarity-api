-- ============================================================
-- V6: Add version column to transactions for JPA @Version support
-- ============================================================
-- Enables optimistic locking on Transaction entity to prevent
-- concurrent modification races (e.g., two users editing the
-- same transaction simultaneously).
-- ============================================================

ALTER TABLE transactions
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

COMMENT ON COLUMN transactions.version
    IS 'Optimistic lock version for JPA @Version';
