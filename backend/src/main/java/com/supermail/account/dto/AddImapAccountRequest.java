package com.supermail.account.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddImapAccountRequest(
        @NotBlank @Email @Size(max = 320) String email,
        @NotBlank @Size(max = 320) String username,
        @NotBlank @Size(max = 4096) String password,
        @NotBlank @Size(max = 255) String imapHost,
        int imapPort,
        @NotBlank @Size(max = 255) String smtpHost,
        int smtpPort) {
}
