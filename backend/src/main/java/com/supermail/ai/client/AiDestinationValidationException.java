package com.supermail.ai.client;

public final class AiDestinationValidationException extends IllegalArgumentException {
    public AiDestinationValidationException() {
        super("AI 服务地址不允许访问");
    }

    public AiDestinationValidationException(Throwable cause) {
        super("AI 服务地址不允许访问", cause);
    }
}
