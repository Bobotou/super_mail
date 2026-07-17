CREATE TABLE mail_folders (
    id UUID PRIMARY KEY,
    account_id UUID NOT NULL REFERENCES mail_accounts(id) ON DELETE CASCADE,
    provider_id VARCHAR(512) NOT NULL,
    name VARCHAR(512) NOT NULL,
    role VARCHAR(32),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_mail_folders_account_provider UNIQUE (account_id, provider_id)
);
