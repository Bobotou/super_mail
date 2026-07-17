package com.supermail.account;

import java.util.UUID;

public record MailAccount(UUID id, UUID userId, ProviderType providerType, String email, AccountStatus status, String encryptedSecret) {
    public static MailAccount newAccount(UUID userId, ProviderType providerType, String email, String encryptedSecret) {
        return new MailAccount(UUID.randomUUID(), userId, providerType, email.trim().toLowerCase(java.util.Locale.ROOT), AccountStatus.PENDING, encryptedSecret);
    }
}
