CREATE TABLE mail_ai_summary_generation_state (
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    message_id UUID NOT NULL REFERENCES mail_messages(id) ON DELETE CASCADE,
    invocation_version BIGINT NOT NULL DEFAULT 0,
    initial_generation_token UUID,
    initial_generation_expires_at TIMESTAMPTZ,
    PRIMARY KEY (user_id, message_id),
    CONSTRAINT ck_mail_ai_summary_generation_version_nonnegative CHECK (invocation_version >= 0),
    CONSTRAINT ck_mail_ai_summary_initial_lease_pair CHECK (
        (initial_generation_token IS NULL AND initial_generation_expires_at IS NULL)
        OR (initial_generation_token IS NOT NULL AND initial_generation_expires_at IS NOT NULL)
    )
);
