-- ============================================================
-- V12: Dev Seed Data (local profile only)
-- ============================================================
-- Fixed UUIDs so the frontend UI, controller stubs, and DB rows
-- all agree on the same IDs during development.
--
-- STUB HOUSEHOLD : 00000000-0000-0000-0000-000000000001
-- STUB USER      : 00000000-0000-0000-0000-000000000002
-- STUB ACCOUNTS  :
--   Cash         : 00000000-0000-0000-0000-000000000010
--   BCA (Bank)   : 00000000-0000-0000-0000-000000000011
--   GoPay        : 00000000-0000-0000-0000-000000000012
-- STUB CATEGORIES (EXPENSE) :
--   Food         : 00000000-0000-0000-0000-000000000020
--   Transport    : 00000000-0000-0000-0000-000000000021
--   Shopping     : 00000000-0000-0000-0000-000000000022
--   Health       : 00000000-0000-0000-0000-000000000023
--   Bills        : 00000000-0000-0000-0000-000000000024
-- STUB CATEGORIES (INCOME) :
--   Salary       : 00000000-0000-0000-0000-000000000025
-- ============================================================

-- ── Household ────────────────────────────────────────────────
INSERT INTO households (id, name, default_currency, created_at, updated_at)
VALUES (
    '00000000-0000-0000-0000-000000000001',
    'Dev Household',
    'IDR',
    now(),
    now()
) ON CONFLICT (id) DO NOTHING;

-- ── User ─────────────────────────────────────────────────────
INSERT INTO users (id, household_id, email, password_hash, display_name, role, created_at, updated_at)
VALUES (
    '00000000-0000-0000-0000-000000000002',
    '00000000-0000-0000-0000-000000000001',
    'dev@clarity.local',
    '$2a$10$placeholder_hash_not_used_yet',
    'Dev User',
    'OWNER',
    now(),
    now()
) ON CONFLICT (id) DO NOTHING;

-- ── Accounts ─────────────────────────────────────────────────
INSERT INTO accounts (id, household_id, name, account_type, currency, is_active, created_at, updated_at)
VALUES
    ('00000000-0000-0000-0000-000000000010', '00000000-0000-0000-0000-000000000001', 'Cash',  'CASH',     'IDR', true, now(), now()),
    ('00000000-0000-0000-0000-000000000011', '00000000-0000-0000-0000-000000000001', 'BCA',   'BANK',     'IDR', true, now(), now()),
    ('00000000-0000-0000-0000-000000000012', '00000000-0000-0000-0000-000000000001', 'GoPay', 'E_WALLET', 'IDR', true, now(), now())
ON CONFLICT (id) DO NOTHING;

-- ── Categories ───────────────────────────────────────────────
INSERT INTO categories (id, household_id, name, icon, color, category_type, sort_order, created_at, updated_at)
VALUES
    ('00000000-0000-0000-0000-000000000020', '00000000-0000-0000-0000-000000000001', 'Food',      '🍜', '#EF4444', 'EXPENSE', 1, now(), now()),
    ('00000000-0000-0000-0000-000000000021', '00000000-0000-0000-0000-000000000001', 'Transport', '🚗', '#F59E0B', 'EXPENSE', 2, now(), now()),
    ('00000000-0000-0000-0000-000000000022', '00000000-0000-0000-0000-000000000001', 'Shopping',  '🛍️', '#8B5CF6', 'EXPENSE', 3, now(), now()),
    ('00000000-0000-0000-0000-000000000023', '00000000-0000-0000-0000-000000000001', 'Health',    '💊', '#10B981', 'EXPENSE', 4, now(), now()),
    ('00000000-0000-0000-0000-000000000024', '00000000-0000-0000-0000-000000000001', 'Bills',     '📱', '#3B82F6', 'EXPENSE', 5, now(), now()),
    ('00000000-0000-0000-0000-000000000025', '00000000-0000-0000-0000-000000000001', 'Salary',    '💰', '#10B981', 'INCOME',  6, now(), now())
ON CONFLICT (id) DO NOTHING;
