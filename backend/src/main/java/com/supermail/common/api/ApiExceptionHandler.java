package com.supermail.common.api;

import com.supermail.account.MailAccountAlreadyConnectedException;
import com.supermail.ai.client.AiServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {
    @ExceptionHandler(MailAccountAlreadyConnectedException.class)
    @ResponseStatus(HttpStatus.CONFLICT)
    ApiError duplicateMailAccount(MailAccountAlreadyConnectedException exception) {
        return new ApiError("MAIL_ACCOUNT_ALREADY_CONNECTED", exception.getMessage());
    }

    @ExceptionHandler(AuthException.class)
    ResponseEntity<ApiError> auth(AuthException exception) {
        return ResponseEntity.status(exception.status())
                .body(new ApiError(exception.code(), exception.publicMessage()));
    }

    @ExceptionHandler(AiServiceException.class)
    ResponseEntity<ApiError> ai(AiServiceException exception) {
        return ResponseEntity.status(exception.status())
                .body(new ApiError(exception.code(), exception.publicMessage()));
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError validation(MethodArgumentNotValidException exception) {
        return new ApiError("VALIDATION_ERROR", "请求参数校验失败。");
    }

    @ExceptionHandler(IllegalArgumentException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    ApiError validation(IllegalArgumentException exception) {
        return new ApiError("VALIDATION_ERROR", "请求参数校验失败。");
    }
}
