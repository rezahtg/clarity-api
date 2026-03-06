-- ============================================================
-- V16: Reminder & Analytics – Household Timezone + Analytics Events
-- ============================================================
-- CLAR-203: Add timezone to households for 8 PM reminder scheduling.
-- CLAR-204: Create analytics_event table for frontend telemetry.
-- ============================================================

-- ── Household Timezone ──────────────────────────────────────
ALTER TABLE households
    ADD COLUMN timezone VARCHAR(50) NOT NULL DEFAULT 'Asia/Jakarta';

COMMENT ON COLUMN households.timezone
    IS 'IANA timezone ID (e.g. Asia/Jakarta). Used by reminder scheduler to send at 8 PM local.';

-- ── Analytics Event ─────────────────────────────────────────
-- Lightweight telemetry table for frontend instrumentation.
-- Separate from audit_event: audit = compliance, analytics = product metrics.
CREATE TABLE analytics_event (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID         NOT NULL REFERENCES households(id),
    user_id         UUID         NOT NULL REFERENCES users(id),
    event_name      VARCHAR(100) NOT NULL,
    payload         JSONB,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_analytics_event_household ON analytics_event(household_id);
CREATE INDEX idx_analytics_event_name      ON analytics_event(event_name);
CREATE INDEX idx_analytics_event_created   ON analytics_event(created_at);

COMMENT ON TABLE analytics_event
    IS 'Frontend telemetry: time-to-submit, page views, feature usage. Not audit-grade.';
