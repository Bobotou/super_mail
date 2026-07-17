package com.supermail.ai.settings;

import java.time.Duration;

public record AiCredentials(String baseUrl, String model, String apiKey, Duration timeout) {
}
