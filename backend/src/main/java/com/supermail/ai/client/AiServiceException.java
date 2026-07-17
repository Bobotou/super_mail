package com.supermail.ai.client;

import org.springframework.http.HttpStatus;

public final class AiServiceException extends RuntimeException {
    private final String code;
    private final String publicMessage;
    private final HttpStatus status;

    public AiServiceException(String code, String publicMessage, HttpStatus status) {
        super(publicMessage);
        this.code = code;
        this.publicMessage = publicMessage;
        this.status = status;
    }

    public String code() {
        return code;
    }

    public String publicMessage() {
        return publicMessage;
    }

    public HttpStatus status() {
        return status;
    }
}
