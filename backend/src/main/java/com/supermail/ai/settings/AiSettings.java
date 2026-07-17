package com.supermail.ai.settings;

import java.time.Instant;
import java.util.UUID;

public record AiSettings(UUID id, UUID userId, String baseUrl, String model,
        String encryptedApiKey, int requestTimeoutSeconds, boolean enabled,
        Instant createdAt, Instant updatedAt) {
}
