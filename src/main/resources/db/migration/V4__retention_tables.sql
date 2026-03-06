-- ============================================================
-- V4: Retention Tables – Daily Activity & Retention State Machine
-- ============================================================
-- The retention engine tracks household engagement using a
-- behavioral state machine. States are computed by nightly
-- scheduled jobs, never dynamically on read.
--
-- State Machine:
--   DAILY_ACTIVE     → logged expense today (streak ≥ 1)
--   MILDLY_INACTIVE  → no activity for 3-7 days
--   AT_RISK          → no activity for 7+ days
-- ============================================================

-- ── Household Daily Activity ────────────────────────────────
-- One row per household per day. Existence = household was active.
-- Inserted when any user in the household logs something that day.
CREATE TABLE household_daily_activity (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID        NOT NULL REFERENCES households(id),
    activity_date   DATE        NOT NULL,
    transaction_count INTEGER   NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT uq_daily_activity UNIQUE (household_id, activity_date)
);

CREATE INDEX idx_daily_activity_household ON household_daily_activity(household_id);
CREATE INDEX idx_daily_activity_date      ON household_daily_activity(activity_date);

COMMENT ON TABLE household_daily_activity
    IS 'Daily activity flag per household. Drives streak calculation.';

-- ── Household Retention State ───────────────────────────────
-- Current retention state for each household. Updated by the
-- nightly retention job. One row per household (singleton).
CREATE TABLE household_retention_state (
    id                  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id        UUID            NOT NULL REFERENCES households(id),
    state               VARCHAR(20)     NOT NULL DEFAULT 'DAILY_ACTIVE'
                        CHECK (state IN ('DAILY_ACTIVE', 'MILDLY_INACTIVE', 'AT_RISK')),
    current_streak      INTEGER         NOT NULL DEFAULT 0,
    longest_streak      INTEGER         NOT NULL DEFAULT 0,
    last_active_date    DATE,
    state_changed_at    TIMESTAMPTZ     NOT NULL DEFAULT now(),
    computed_at         TIMESTAMPTZ     NOT NULL DEFAULT now(),
    created_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ     NOT NULL DEFAULT now(),

    CONSTRAINT uq_retention_household UNIQUE (household_id)
);

COMMENT ON TABLE household_retention_state
    IS 'Behavioral retention state machine per household. Computed by nightly job, never on read.';
COMMENT ON COLUMN household_retention_state.state
    IS 'DAILY_ACTIVE (streak ≥ 1), MILDLY_INACTIVE (3-7 days gap), AT_RISK (7+ days gap)';
COMMENT ON COLUMN household_retention_state.current_streak
    IS 'Consecutive days with at least one logged transaction';
