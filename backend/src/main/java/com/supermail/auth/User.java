package com.supermail.auth;

import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

public record User(UUID id, String email, String passwordHash, Instant createdAt, Instant updatedAt) {
    public static User newUser(String email, String passwordHash) {
        return new User(UUID.randomUUID(), email.trim().toLowerCase(Locale.ROOT), passwordHash, null, null);
    }
}
