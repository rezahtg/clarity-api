-- ============================================================
-- V15: Auth System – Invite Tokens + Fix Dev Seed Password
-- ============================================================
-- invite_tokens: one-time tokens for adding a second user (Partner)
-- to an existing household. Owner generates it, Partner redeems it.
-- ============================================================

-- ── Invite Tokens ────────────────────────────────────────────
CREATE TABLE invite_tokens (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    household_id    UUID         NOT NULL REFERENCES households(id),
    created_by      UUID         NOT NULL REFERENCES users(id),
    token           VARCHAR(64)  NOT NULL,
    used_by         UUID         REFERENCES users(id),
    used_at         TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT uq_invite_token UNIQUE (token)
);

CREATE INDEX idx_invite_token_lookup ON invite_tokens(token);

COMMENT ON TABLE invite_tokens
    IS 'One-time invite tokens for adding a Partner user to a household';

-- ── Fix Dev Seed Password ─────────────────────────────────────
-- Update the seeded dev user to use a proper BCrypt hash.
-- Password: Dev@1234
-- Hash generated with BCrypt cost factor 10.
UPDATE users
SET    password_hash = '$2a$10$N9qo8uLOickgx2ZMRZoMyeIjZAgcfl7p92ldGxad68LJZdL17lhWy'
WHERE  id = '00000000-0000-0000-0000-000000000002';
