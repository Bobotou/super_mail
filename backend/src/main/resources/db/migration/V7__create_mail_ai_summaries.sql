CREATE TABLE mail_ai_summaries (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_id UUID NOT NULL REFERENCES mail_messages(id) ON DELETE CASCADE,
    summary_json JSONB NOT NULL,
    model VARCHAR(255) NOT NULL,
    source_truncated BOOLEAN NOT NULL DEFAULT FALSE,
    generated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_mail_ai_summaries_user_message UNIQUE (user_id, message_id)
);
