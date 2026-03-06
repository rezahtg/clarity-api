-- ============================================================
-- V10: weekly_review_log
-- ============================================================
-- Records completed weekly reviews per household.
-- One row per (household_id, week_start_date).
--
-- WHY A DEDICATED TABLE (not a column on household_retention_state):
--   Review is a one-time-per-week action. The flag must persist
--   across the week and reset next Monday. A separate table makes
--   the history auditable and the reset trivial (just INSERT
--   the new week's row rather than UPDATE).
-- ============================================================

CREATE TABLE weekly_review_log (
    id                  UUID        NOT NULL DEFAULT gen_random_uuid(),
    household_id        UUID        NOT NULL,
    week_start_date     DATE        NOT NULL,   -- Monday of the reviewed week (UTC)
    review_completed    BOOLEAN     NOT NULL DEFAULT FALSE,
    completed_at        TIMESTAMPTZ,
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),

    CONSTRAINT pk_weekly_review_log PRIMARY KEY (id),
    CONSTRAINT uq_weekly_review_log UNIQUE (household_id, week_start_date),
    CONSTRAINT fk_wrl_household FOREIGN KEY (household_id)
        REFERENCES households(id) ON DELETE CASCADE
);

-- Index for quick lookup: "has this household reviewed this week?"
CREATE INDEX idx_wrl_household_week ON weekly_review_log (household_id, week_start_date DESC);
