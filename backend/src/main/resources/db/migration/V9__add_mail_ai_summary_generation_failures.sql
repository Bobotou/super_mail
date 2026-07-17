CREATE TABLE mail_ai_summary_generation_failure (
    user_id UUID NOT NULL,
    message_id UUID NOT NULL,
    invocation_version BIGINT NOT NULL,
    error_code VARCHAR(64) NOT NULL,
    error_message VARCHAR(500) NOT NULL,
    http_status INTEGER NOT NULL,
    completed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ NOT NULL,
    PRIMARY KEY (user_id, message_id, invocation_version),
    CONSTRAINT fk_mail_ai_summary_generation_failure_state
        FOREIGN KEY (user_id, message_id)
        REFERENCES mail_ai_summary_generation_state(user_id, message_id)
        ON DELETE CASCADE,
    CONSTRAINT ck_mail_ai_summary_generation_failure_version_positive CHECK (invocation_version > 0),
    CONSTRAINT ck_mail_ai_summary_generation_failure_http_status CHECK (http_status BETWEEN 400 AND 599),
    CONSTRAINT ck_mail_ai_summary_generation_failure_expiry CHECK (expires_at > completed_at)
);
