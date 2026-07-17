package com.supermail.account;

import java.util.UUID;

public record MailAccountResponse(UUID id, ProviderType providerType, String email, AccountStatus status) {
    static MailAccountResponse from(MailAccount account) {
        return new MailAccountResponse(account.id(), account.providerType(), account.email(), account.status());
    }
}
