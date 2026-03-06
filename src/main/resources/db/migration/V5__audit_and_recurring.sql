-- ============================================================
-- V5: Audit & Recurring Tables
-- ============================================================
-- audit_event    : Immutable event log for compliance & debugging.
-- recurring_rule : Definitions for recurring expenses/income.
-- recurring_instance : Generated instances, with idempotency keys
--                      to prevent duplicate transaction creation.
-- ============================================================

-- ── Audit Event ─────────────────────────────────────────────
-- Immutable event log. Every state-changing operation is recorded.
-- Payload is stored as JSONB for flexible schema evolution.
CREATE TABLE audit_event (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            REFERENCES households(id),
    actor_id        UUID            REFERENCES users(id),
    action          VARCHAR(50)     NOT NULL,
    entity_type     VARCHAR(50)     NOT NULL,
    entity_id       UUID,
    payload         JSONB,
    ip_address      VARCHAR(45),
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_household  ON audit_event(household_id);
CREATE INDEX idx_audit_actor      ON audit_event(actor_id);
CREATE INDEX idx_audit_action     ON audit_event(action);
CREATE INDEX idx_audit_entity     ON audit_event(entity_type, entity_id);
CREATE INDEX idx_audit_created    ON audit_event(created_at);

COMMENT ON TABLE audit_event
    IS 'Immutable audit log. INSERT-ONLY. Tracks all state-changing operations.';

-- ── Recurring Rule ──────────────────────────────────────────
-- Defines a recurring expense or income that auto-generates
-- transactions on a schedule.
CREATE TABLE recurring_rule (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID            NOT NULL REFERENCES households(id),
    account_id      UUID            NOT NULL REFERENCES accounts(id),
    category_id     UUID            NOT NULL REFERENCES categories(id),
    created_by      UUID            NOT NULL REFERENCES users(id),
    name            VARCHAR(100)    NOT NULL,
    amount          NUMERIC(18, 2)  NOT NULL CHECK (amount > 0),
    frequency       VARCHAR(20)     NOT NULL
                    CHECK (frequency IN ('DAILY', 'WEEKLY', 'BIWEEKLY', 'MONTHLY', 'YEARLY')),
    transaction_type VARCHAR(10)    NOT NULL DEFAULT 'EXPENSE'
                    CHECK (transaction_type IN ('EXPENSE', 'INCOME')),
    description     VARCHAR(255),
    start_date      DATE            NOT NULL,
    end_date        DATE,
    next_due_date   DATE            NOT NULL,
    is_active       BOOLEAN         NOT NULL DEFAULT true,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now()
);

CREATE INDEX idx_recurring_rule_household  ON recurring_rule(household_id);
CREATE INDEX idx_recurring_rule_next_due   ON recurring_rule(next_due_date);
CREATE INDEX idx_recurring_rule_active     ON recurring_rule(is_active) WHERE is_active = true;

COMMENT ON TABLE recurring_rule
    IS 'Recurring expense/income rule definitions. Processed by scheduled job.';

-- ── Recurring Instance ──────────────────────────────────────
-- Generated instances of recurring rules. Each instance generates
-- exactly one transaction. Idempotency key prevents duplicates
-- if the scheduled job runs twice.
CREATE TABLE recurring_instance (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    recurring_rule_id UUID            NOT NULL REFERENCES recurring_rule(id),
    transaction_id    UUID            REFERENCES transactions(id),
    due_date          DATE            NOT NULL,
    status            VARCHAR(20)     NOT NULL DEFAULT 'PENDING'
                      CHECK (status IN ('PENDING', 'PROCESSED', 'SKIPPED', 'FAILED')),
    idempotency_key   VARCHAR(64)     NOT NULL,
    processed_at      TIMESTAMPTZ,
    created_at        TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_recurring_instance_idempotency UNIQUE (idempotency_key)
);

CREATE INDEX idx_recurring_instance_rule   ON recurring_instance(recurring_rule_id);
CREATE INDEX idx_recurring_instance_status ON recurring_instance(status) WHERE status = 'PENDING';

COMMENT ON TABLE recurring_instance
    IS 'Generated instances of recurring rules. Idempotent: duplicate processing is prevented.';
