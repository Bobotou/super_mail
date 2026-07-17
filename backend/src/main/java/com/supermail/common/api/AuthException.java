package com.supermail.common.api;

import org.springframework.http.HttpStatus;

public class AuthException extends RuntimeException {
    private final String code;
    private final String publicMessage;
    private final HttpStatus status;

    public AuthException() {
        this("INVALID_CREDENTIALS", "邮箱或密码不正确。", HttpStatus.UNAUTHORIZED);
    }

    private AuthException(String code, String publicMessage, HttpStatus status) {
        super(publicMessage);
        this.code = code;
        this.publicMessage = publicMessage;
        this.status = status;
    }

    public static AuthException emailAlreadyRegistered() {
        return new AuthException("EMAIL_ALREADY_REGISTERED", "该邮箱已注册。", HttpStatus.CONFLICT);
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
