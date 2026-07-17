package com.supermail.ai.client;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record OpenAiChatRequest(String model, List<ChatMessage> messages,
        double temperature, @JsonProperty("max_tokens") int maxTokens,
        @JsonProperty("response_format") ResponseFormat responseFormat,
        @JsonProperty("enable_thinking") Boolean enableThinking) {
    public record ResponseFormat(String type) {
    }

    public record ChatMessage(String role, String content) {
    }
}
