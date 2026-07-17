package com.supermail.ai.settings.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AiSettingsRequest(
        @NotBlank @Size(max = 2048) String baseUrl,
        @NotBlank @Size(max = 255) String model,
        @Size(max = 4096) String apiKey,
        @Min(10) @Max(180) int requestTimeoutSeconds,
        boolean enabled) {
}
