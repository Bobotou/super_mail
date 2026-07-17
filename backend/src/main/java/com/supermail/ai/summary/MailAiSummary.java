package com.supermail.ai.summary;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record MailAiSummary(UUID id, UUID userId, UUID messageId, Content summary, String model,
        boolean sourceTruncated, Instant generatedAt) {
    public record Content(String overview, List<String> keyPoints, List<ActionItem> actionItems,
            List<String> importantFacts, List<String> risks) {
    }

    public record ActionItem(String task, String owner, String deadline) {
    }
}
