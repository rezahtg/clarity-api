-- ============================================================
-- V9: household_daily_activity
-- ============================================================
-- Records whether a household made at least one transaction
-- on a given calendar day. This is the RAW SIGNAL consumed
-- by the nightly RetentionScheduler.
--
-- IF NOT EXISTS: this migration was originally deployed as V8
-- on some instances before the numbering was corrected. Using
-- IF NOT EXISTS keeps the migration idempotent so Flyway can
-- apply it without error on both fresh and existing schemas.
-- ============================================================

CREATE TABLE IF NOT EXISTS household_daily_activity (
    id              UUID        NOT NULL DEFAULT gen_random_uuid(),
    household_id    UUID        NOT NULL,
    activity_date   DATE        NOT NULL,
    transaction_count INT       NOT NULL DEFAULT 1,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_household_daily_activity PRIMARY KEY (id),
    CONSTRAINT uq_household_daily_activity UNIQUE (household_id, activity_date),
    CONSTRAINT fk_hda_household FOREIGN KEY (household_id)
        REFERENCES households(id) ON DELETE CASCADE
);

-- IF NOT EXISTS on indexes: same idempotency guarantee
CREATE INDEX IF NOT EXISTS idx_hda_activity_date
    ON household_daily_activity (activity_date);

CREATE INDEX IF NOT EXISTS idx_hda_household_date
    ON household_daily_activity (household_id, activity_date DESC);

-- CREATE OR REPLACE is already idempotent
CREATE OR REPLACE FUNCTION fn_update_hda_timestamp()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = now();
    RETURN NEW;
END;
$$;

-- DROP IF EXISTS before recreate — trigger CREATE is not idempotent
DROP TRIGGER IF EXISTS trg_hda_updated_at ON household_daily_activity;
CREATE TRIGGER trg_hda_updated_at
    BEFORE UPDATE ON household_daily_activity
    FOR EACH ROW EXECUTE FUNCTION fn_update_hda_timestamp();

COMMENT ON TABLE household_daily_activity IS
    'Daily activity signal for the retention state machine. '
    'UPSERT on each Quick Add. Read by RetentionScheduler nightly.';
