CREATE TABLE ai_settings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    base_url VARCHAR(2048) NOT NULL,
    model VARCHAR(255) NOT NULL,
    encrypted_api_key TEXT NOT NULL,
    request_timeout_seconds INTEGER NOT NULL DEFAULT 60,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_ai_settings_user UNIQUE (user_id),
    CONSTRAINT ck_ai_settings_timeout CHECK (request_timeout_seconds BETWEEN 10 AND 180)
);
