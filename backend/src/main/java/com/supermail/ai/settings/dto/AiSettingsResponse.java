package com.supermail.ai.settings.dto;

import java.time.Instant;

public record AiSettingsResponse(boolean configured, String baseUrl, String model,
        String maskedApiKey, Integer requestTimeoutSeconds, Boolean enabled, Instant updatedAt) {
}
