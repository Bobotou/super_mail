package com.supermail.ai.summary.dto;

import com.supermail.ai.summary.MailAiSummary.ActionItem;
import java.time.Instant;
import java.util.List;

public record MailSummaryResponse(boolean generated, String overview, List<String> keyPoints, List<ActionItem> actionItems,
        List<String> importantFacts, List<String> risks, Boolean sourceTruncated, String model, Instant generatedAt) {
    public static MailSummaryResponse notGenerated() {
        return new MailSummaryResponse(false, null, List.of(), List.of(), List.of(), List.of(), null, null, null);
    }
}
