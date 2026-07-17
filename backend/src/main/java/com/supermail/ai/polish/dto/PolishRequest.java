package com.supermail.ai.polish.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record PolishRequest(@Size(max = 500) String subject,
        @NotBlank @Size(max = 50000) String bodyText,
        @Size(max = 100000) String bodyHtml) {
}
