package com.supermail.ai.summary;

import com.supermail.ai.client.AiServiceException;
import com.supermail.ai.summary.dto.MailSummaryResponse;
import com.supermail.message.MailMessage;
import com.supermail.message.MailMessageRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.jsoup.Jsoup;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MailSummaryService {
    private static final long FOLLOWER_POLL_MILLIS = 50;
    private static final long FOLLOWER_MAX_POLL_MILLIS = 500;

    private final MailMessageRepository messages;
    private final MailAiSummaryRepository summaries;
    private final MailSummaryGenerationRepository generations;
    private final MailSummaryAgent agent;
    private final MailSummaryWaitPolicy waitPolicy;

    public MailSummaryService(MailMessageRepository messages, MailAiSummaryRepository summaries,
            MailSummaryGenerationRepository generations, MailSummaryAgent agent, MailSummaryWaitPolicy waitPolicy) {
        this.messages = messages;
        this.summaries = summaries;
        this.generations = generations;
        this.agent = agent;
        this.waitPolicy = waitPolicy;
    }

    public MailSummaryResponse get(UUID userId, UUID messageId) {
        requireOwnedMessage(userId, messageId);
        return summaries.find(userId, messageId).map(MailSummaryService::response).orElseGet(MailSummaryResponse::notGenerated);
    }

    public MailSummaryResponse generate(UUID userId, UUID messageId, boolean regenerate) {
        MailMessage message = requireOwnedMessage(userId, messageId);
        if (regenerate) {
            return regenerate(userId, messageId, message);
        }
        return generateInitial(userId, messageId, message);
    }

    private MailSummaryResponse generateInitial(UUID userId, UUID messageId, MailMessage message) {
        long pollMillis = FOLLOWER_POLL_MILLIS;
        Long observedVersion = null;
        long deadline = waitPolicy.newDeadline();
        while (true) {
            if (observedVersion != null) {
                waitPolicy.verifyNotExpired(deadline);
            }
            MailSummaryGenerationRepository.InitialGeneration generation = generations.beginInitial(
                    userId, messageId, observedVersion);
            if (observedVersion != null) {
                waitPolicy.verifyNotExpired(deadline);
            }
            if (generation.status() == MailSummaryGenerationRepository.InitialGeneration.Status.CACHED) {
                return response(generation.cached());
            }
            if (generation.status() == MailSummaryGenerationRepository.InitialGeneration.Status.FAILED) {
                throw generation.failure();
            }
            if (generation.status() == MailSummaryGenerationRepository.InitialGeneration.Status.WAITING) {
                observedVersion = generation.version();
                waitPolicy.waitForNextPoll(pollMillis, deadline);
                pollMillis = Math.min(pollMillis * 2, FOLLOWER_MAX_POLL_MILLIS);
                continue;
            }

            try {
                MailSummaryAgent.GeneratedSummary generated = agent.summarize(userId, textContent(message));
                MailAiSummary candidate = new MailAiSummary(UUID.randomUUID(), userId, messageId,
                        generated.summary(), generated.model(), generated.sourceTruncated(), Instant.now());
                Optional<MailAiSummary> saved = generations.completeInitial(
                        userId, messageId, generation.token(), generation.version(), candidate);
                if (saved.isPresent()) {
                    return response(saved.get());
                }
            } catch (RuntimeException exception) {
                AiServiceException failure = stableFailure(exception);
                generations.failInitial(userId, messageId, generation.token(), generation.version(), failure);
                throw failure;
            } catch (Error exception) {
                generations.releaseInitial(userId, messageId, generation.token());
                throw exception;
            }
        }
    }

    private static AiServiceException stableFailure(RuntimeException exception) {
        if (exception instanceof AiServiceException failure) {
            return failure;
        }
        return new AiServiceException("AI_SUMMARY_FAILED", "AI 邮件总结生成失败，请稍后重试", HttpStatus.BAD_GATEWAY);
    }

    private MailSummaryResponse regenerate(UUID userId, UUID messageId, MailMessage message) {
        long version = generations.beginRegeneration(userId, messageId);
        MailSummaryAgent.GeneratedSummary generated = agent.summarize(userId, textContent(message));
        MailAiSummary candidate = new MailAiSummary(UUID.randomUUID(), userId, messageId,
                generated.summary(), generated.model(), generated.sourceTruncated(), Instant.now());
        return response(generations.completeRegeneration(userId, messageId, version, candidate).orElse(candidate));
    }

    private MailMessage requireOwnedMessage(UUID userId, UUID messageId) {
        return messages.findByIdForUser(userId, messageId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    private static MailMessage textContent(MailMessage message) {
        if (message.bodyText() != null && !message.bodyText().isBlank() || message.bodyHtml() == null || message.bodyHtml().isBlank()) {
            return message;
        }
        return message.withContent(message.subject(), Jsoup.parse(message.bodyHtml()).text(), message.bodyHtml(), message.isRead());
    }

    private static MailSummaryResponse response(MailAiSummary summary) {
        MailAiSummary.Content content = summary.summary();
        return new MailSummaryResponse(true, content.overview(), content.keyPoints(), content.actionItems(), content.importantFacts(),
                content.risks(), summary.sourceTruncated(), summary.model(), summary.generatedAt());
    }
}
