package com.supermail.ai.polish.dto;

import java.util.List;

public record PolishResponse(String bodyText, String bodyHtml, List<String> changeNotes) {
}
