package com.supermail.mailfolder;

import java.util.UUID;

public record MailFolder(UUID id, UUID accountId, String providerId, String name, String role) {
    public static MailFolder newFolder(UUID accountId, String providerId, String name) {
        return new MailFolder(UUID.randomUUID(), accountId, providerId, name, null);
    }
}
