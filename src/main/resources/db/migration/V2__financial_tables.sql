-- ============================================================
-- V2: Financial Tables – Categories, Transactions, Ledger Entries
-- ============================================================
-- The double-entry ledger is the financial heart of Clarity.
--
-- INVARIANT: ledger_entries is INSERT-ONLY.
-- A PostgreSQL trigger enforces this at the database level,
-- preventing UPDATE and DELETE even if application code has bugs.
-- ============================================================

-- ── Categories ──────────────────────────────────────────────
-- Per-household expense/income categories with optional budget.
CREATE TABLE categories (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            NOT NULL REFERENCES households(id),
    name            VARCHAR(50)     NOT NULL,
    icon            VARCHAR(50),
    color           VARCHAR(7),
    category_type   VARCHAR(10)     NOT NULL DEFAULT 'EXPENSE'
                    CHECK (category_type IN ('EXPENSE', 'INCOME')),
    monthly_budget  NUMERIC(18, 2),
    is_active       BOOLEAN         NOT NULL DEFAULT true,
    sort_order      INTEGER         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_category_household_name UNIQUE (household_id, name)
);

CREATE INDEX idx_categories_household ON categories(household_id);

COMMENT ON TABLE categories IS 'Expense/income categories per household, with optional monthly budget';

-- ── Transactions ────────────────────────────────────────────
-- The user-facing "expense" or "income" record.
-- Each transaction generates exactly one pair of ledger entries.
CREATE TABLE transactions (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id      UUID            NOT NULL REFERENCES households(id),
    account_id        UUID            NOT NULL REFERENCES accounts(id),
    category_id       UUID            NOT NULL REFERENCES categories(id),
    recorded_by       UUID            NOT NULL REFERENCES users(id),
    amount            NUMERIC(18, 2)  NOT NULL CHECK (amount > 0),
    transaction_type  VARCHAR(10)     NOT NULL DEFAULT 'EXPENSE'
                      CHECK (transaction_type IN ('EXPENSE', 'INCOME')),
    description       VARCHAR(255),
    transaction_date  TIMESTAMPTZ     NOT NULL DEFAULT now(),
    idempotency_key   VARCHAR(64)     NOT NULL,
    created_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_transaction_idempotency UNIQUE (idempotency_key)
);

CREATE INDEX idx_transactions_household      ON transactions(household_id);
CREATE INDEX idx_transactions_account        ON transactions(account_id);
CREATE INDEX idx_transactions_category       ON transactions(category_id);
CREATE INDEX idx_transactions_date           ON transactions(transaction_date);
CREATE INDEX idx_transactions_household_date ON transactions(household_id, transaction_date);

COMMENT ON TABLE transactions IS 'User-facing expense/income records. Each generates a ledger entry pair.';

-- ── Ledger Entries ──────────────────────────────────────────
-- Double-entry bookkeeping rows. Every financial event creates
-- exactly TWO entries: one debit, one credit, for the same amount.
--
-- *** THIS TABLE IS INSERT-ONLY ***
-- No application code should ever UPDATE or DELETE these rows.
-- The trigger below enforces this at the database level.
CREATE TABLE ledger_entries (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    transaction_id      UUID            NOT NULL REFERENCES transactions(id),
    debit_account_id    UUID            NOT NULL REFERENCES accounts(id),
    credit_account_id   UUID            NOT NULL REFERENCES accounts(id),
    amount              NUMERIC(18, 2)  NOT NULL CHECK (amount > 0),
    entry_date          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT chk_different_accounts
        CHECK (debit_account_id != credit_account_id)
);

CREATE INDEX idx_ledger_transaction    ON ledger_entries(transaction_id);
CREATE INDEX idx_ledger_debit_account  ON ledger_entries(debit_account_id);
CREATE INDEX idx_ledger_credit_account ON ledger_entries(credit_account_id);
CREATE INDEX idx_ledger_entry_date     ON ledger_entries(entry_date);

COMMENT ON TABLE ledger_entries IS 'INSERT-ONLY double-entry ledger. Never update or delete.';

-- ── Immutability Trigger ────────────────────────────────────
-- Prevents UPDATE and DELETE on ledger_entries at the DB level.
-- This is a safety net: even if application code has a bug,
-- the database will reject any attempt to mutate ledger rows.
CREATE OR REPLACE FUNCTION fn_prevent_ledger_mutation()
RETURNS TRIGGER AS $$
BEGIN
    RAISE EXCEPTION 'ledger_entries is immutable: % operations are forbidden', TG_OP;
    RETURN NULL;
END;
$$ LANGUAGE plpgsql;

CREATE TRIGGER trg_ledger_immutable
    BEFORE UPDATE OR DELETE ON ledger_entries
    FOR EACH ROW
    EXECUTE FUNCTION fn_prevent_ledger_mutation();

COMMENT ON TRIGGER trg_ledger_immutable ON ledger_entries
    IS 'Enforces INSERT-ONLY invariant on the double-entry ledger';
