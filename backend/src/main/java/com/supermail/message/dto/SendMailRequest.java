package com.supermail.message.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.UUID;

public record SendMailRequest(
        @NotNull UUID accountId,
        @Email @NotBlank String to,
        @Email String cc,
        @Email String bcc,
        @NotBlank String subject,
        @NotBlank String bodyText,
        String bodyHtml) {
}
