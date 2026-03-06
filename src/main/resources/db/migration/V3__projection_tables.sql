-- ============================================================
-- V3: Projection Tables – Balance, Weekly, Monthly, Category Summaries
-- ============================================================
-- Pre-computed materialized projections. These are the ONLY source
-- of truth for balances and dashboard numbers. NEVER compute
-- balances dynamically from SUM(ledger_entries) – that violates
-- the Gatekeeper Rule.
--
-- account_balance_projection uses a `version` column for
-- JPA @Version optimistic locking, preventing lost-update races
-- when two concurrent transactions update the same account balance.
-- ============================================================

-- ── Account Balance Projection ──────────────────────────────
-- Current balance per account. Updated atomically in the same
-- DB transaction as the ledger insert.
CREATE TABLE account_balance_projection (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    account_id      UUID            NOT NULL REFERENCES accounts(id),
    household_id    UUID            NOT NULL REFERENCES households(id),
    balance         NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    last_updated_at TIMESTAMPTZ     NOT NULL DEFAULT now(),
    version         BIGINT          NOT NULL DEFAULT 0,

    CONSTRAINT uq_balance_account UNIQUE (account_id)
);

CREATE INDEX idx_balance_household ON account_balance_projection(household_id);

COMMENT ON TABLE account_balance_projection
    IS 'Pre-computed account balance. Updated atomically with ledger inserts. Uses @Version for optimistic locking.';
COMMENT ON COLUMN account_balance_projection.version
    IS 'Optimistic lock version for JPA @Version. Prevents concurrent balance corruption.';

-- ── Weekly Household Summary ────────────────────────────────
-- Pre-computed weekly totals per household.
-- Computed by nightly scheduled job, not on read.
CREATE TABLE weekly_household_summary (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            NOT NULL REFERENCES households(id),
    week_start      DATE            NOT NULL,
    total_expense   NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    total_income    NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    transaction_count INTEGER       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_weekly_summary UNIQUE (household_id, week_start)
);

CREATE INDEX idx_weekly_summary_household ON weekly_household_summary(household_id);
CREATE INDEX idx_weekly_summary_week      ON weekly_household_summary(week_start);

COMMENT ON TABLE weekly_household_summary
    IS 'Pre-computed weekly expense/income totals per household';

-- ── Monthly Household Summary ───────────────────────────────
-- Pre-computed monthly totals per household.
CREATE TABLE monthly_household_summary (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            NOT NULL REFERENCES households(id),
    year_month      VARCHAR(7)      NOT NULL,  -- Format: 'YYYY-MM'
    total_expense   NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    total_income    NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    transaction_count INTEGER       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_monthly_summary UNIQUE (household_id, year_month)
);

CREATE INDEX idx_monthly_summary_household ON monthly_household_summary(household_id);

COMMENT ON TABLE monthly_household_summary
    IS 'Pre-computed monthly expense/income totals per household';

-- ── Category Monthly Summary ────────────────────────────────
-- Pre-computed monthly totals per category within a household.
-- Powers the "spending by category" dashboard widget.
CREATE TABLE category_monthly_summary (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            NOT NULL REFERENCES households(id),
    category_id     UUID            NOT NULL REFERENCES categories(id),
    year_month      VARCHAR(7)      NOT NULL,  -- Format: 'YYYY-MM'
    total_amount    NUMERIC(18, 2)  NOT NULL DEFAULT 0.00,
    transaction_count INTEGER       NOT NULL DEFAULT 0,
    budget_amount   NUMERIC(18, 2),
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_category_monthly UNIQUE (household_id, category_id, year_month)
);

CREATE INDEX idx_cat_monthly_household ON category_monthly_summary(household_id);
CREATE INDEX idx_cat_monthly_category  ON category_monthly_summary(category_id);

COMMENT ON TABLE category_monthly_summary
    IS 'Pre-computed monthly totals per category. Powers spending-by-category dashboard.';
