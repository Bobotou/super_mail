CREATE TABLE mail_messages (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES mail_accounts(id) ON DELETE CASCADE,
    folder VARCHAR(32) NOT NULL,
    provider_uid BIGINT,
    from_address VARCHAR(320) NOT NULL,
    to_addresses TEXT NOT NULL,
    subject TEXT NOT NULL,
    body_text TEXT NOT NULL,
    sent_at TIMESTAMPTZ,
    received_at TIMESTAMPTZ,
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_mail_messages_account_folder_uid UNIQUE (account_id, folder, provider_uid)
);

CREATE INDEX idx_mail_messages_account_folder_received_at
    ON mail_messages (account_id, folder, received_at DESC);
