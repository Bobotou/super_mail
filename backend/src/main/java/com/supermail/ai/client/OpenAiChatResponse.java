package com.supermail.ai.client;

import java.util.List;

public record OpenAiChatResponse(String model, List<Choice> choices) {
    public record Choice(Message message) {
    }

    public record Message(String content) {
    }
}
