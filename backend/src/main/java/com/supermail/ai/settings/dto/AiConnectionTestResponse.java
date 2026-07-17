package com.supermail.ai.settings.dto;

public record AiConnectionTestResponse(boolean success, String model, long latencyMs) {
}
