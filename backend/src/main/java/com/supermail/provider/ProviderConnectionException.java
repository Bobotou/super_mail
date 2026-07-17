package com.supermail.provider;

public final class ProviderConnectionException extends RuntimeException {
    public enum Reason {
        INVALID_CONFIGURATION,
        AUTHENTICATION_FAILED
    }

    private final Reason reason;

    public ProviderConnectionException(Reason reason, String message, Throwable cause) {
        super(message, cause);
        this.reason = reason;
    }

    public Reason reason() {
        return reason;
    }
}
