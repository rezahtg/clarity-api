-- ============================================================
-- V1: Core Tables – Households, Users, Accounts
-- ============================================================
-- Foundation tables for the Clarity multi-tenant model.
-- Every entity is scoped to a household (the "couple" unit).
-- Default currency: IDR (Indonesian Rupiah).
-- ============================================================

-- Enable UUID generation
CREATE EXTENSION IF NOT EXISTS "pgcrypto";

-- ── Households ──────────────────────────────────────────────
-- A household represents a couple. All financial data is scoped here.
CREATE TABLE households (
    id               UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name             VARCHAR(100)  NOT NULL,
    default_currency VARCHAR(3)    NOT NULL DEFAULT 'IDR',
    created_at       TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ   NOT NULL DEFAULT now()
);

COMMENT ON TABLE households IS 'Top-level entity representing a couple/family unit';

-- ── Users ───────────────────────────────────────────────────
-- Each user belongs to exactly one household.
-- Roles: OWNER (created the household) or PARTNER (invited).
CREATE TABLE users (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID          NOT NULL REFERENCES households(id),
    email           VARCHAR(255)  NOT NULL,
    password_hash   VARCHAR(255)  NOT NULL,
    display_name    VARCHAR(100)  NOT NULL,
    role            VARCHAR(20)   NOT NULL DEFAULT 'OWNER'
                    CHECK (role IN ('OWNER', 'PARTNER')),
    is_active       BOOLEAN       NOT NULL DEFAULT true,
    last_login_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),

    CONSTRAINT uq_users_email UNIQUE (email)
);

CREATE INDEX idx_users_household ON users(household_id);

COMMENT ON TABLE users IS 'Application users, each belonging to one household';

-- ── Accounts ────────────────────────────────────────────────
-- Financial accounts owned by a household (cash, bank, e-wallet, etc.)
CREATE TABLE accounts (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID          NOT NULL REFERENCES households(id),
    name            VARCHAR(100)  NOT NULL,
    account_type    VARCHAR(20)   NOT NULL
                    CHECK (account_type IN ('CASH', 'BANK', 'CREDIT_CARD', 'E_WALLET')),
    currency        VARCHAR(3)    NOT NULL DEFAULT 'IDR',
    is_active       BOOLEAN       NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ   NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ   NOT NULL DEFAULT now()
);

CREATE INDEX idx_accounts_household ON accounts(household_id);

COMMENT ON TABLE accounts IS 'Financial accounts (cash, bank, credit card, e-wallet) per household';
