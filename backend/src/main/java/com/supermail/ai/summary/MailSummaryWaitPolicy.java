package com.supermail.ai.summary;

import com.supermail.ai.client.AiServiceException;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class MailSummaryWaitPolicy {
    private static final int FOLLOWER_DEADLINE_MARGIN_SECONDS = 5;
    private static final Duration DEFAULT_DEADLINE = Duration.ofSeconds(
            MailSummaryGenerationRepository.MAX_AI_REQUEST_TIMEOUT_SECONDS
                    + MailSummaryGenerationRepository.LEASE_SAFETY_MARGIN_SECONDS
                    + FOLLOWER_DEADLINE_MARGIN_SECONDS);

    private final long deadlineNanos;

    public MailSummaryWaitPolicy() {
        this(DEFAULT_DEADLINE);
    }

    MailSummaryWaitPolicy(Duration deadline) {
        if (deadline.isZero() || deadline.isNegative()) {
            throw new IllegalArgumentException("summary follower deadline must be positive");
        }
        this.deadlineNanos = deadline.toNanos();
    }

    long newDeadline() {
        return System.nanoTime() + deadlineNanos;
    }

    void verifyNotExpired(long deadline) {
        if (deadline - System.nanoTime() <= 0) {
            throw timeout();
        }
    }

    void waitForNextPoll(long requestedMillis, long deadline) {
        long remainingNanos = deadline - System.nanoTime();
        if (remainingNanos <= 0) {
            throw timeout();
        }
        long sleepNanos = Math.min(TimeUnit.MILLISECONDS.toNanos(requestedMillis), remainingNanos);
        try {
            long sleepMillis = TimeUnit.NANOSECONDS.toMillis(sleepNanos);
            int extraNanos = (int) (sleepNanos - TimeUnit.MILLISECONDS.toNanos(sleepMillis));
            Thread.sleep(sleepMillis, extraNanos);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new AiServiceException("AI_SUMMARY_WAIT_INTERRUPTED", "等待 AI 邮件总结结果时被中断，请重试",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private static AiServiceException timeout() {
        return new AiServiceException("AI_SUMMARY_WAIT_TIMEOUT", "等待 AI 邮件总结结果超时，请重试",
                HttpStatus.GATEWAY_TIMEOUT);
    }
}
