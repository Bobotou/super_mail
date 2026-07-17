package com.supermail.ai.summary;

import com.supermail.ai.client.AiServiceException;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

@Repository
public class MailSummaryGenerationRepository {
    static final int MAX_AI_REQUEST_TIMEOUT_SECONDS = 180;
    static final int LEASE_SAFETY_MARGIN_SECONDS = 15;
    private static final int INITIAL_LEASE_SECONDS = MAX_AI_REQUEST_TIMEOUT_SECONDS + LEASE_SAFETY_MARGIN_SECONDS;
    private static final int FAILURE_OBSERVATION_SECONDS = 300;

    private final JdbcTemplate jdbc;
    private final MailAiSummaryRepository summaries;

    public MailSummaryGenerationRepository(JdbcTemplate jdbc, MailAiSummaryRepository summaries) {
        this.jdbc = jdbc;
        this.summaries = summaries;
    }

    @Transactional
    public InitialGeneration beginInitial(UUID userId, UUID messageId, Long observedVersion) {
        ensureState(userId, messageId);
        GenerationState state = lockState(userId, messageId);
        if (observedVersion != null) {
            Optional<AiServiceException> failure = findFailure(userId, messageId, observedVersion);
            if (failure.isPresent()) {
                return InitialGeneration.failed(observedVersion, failure.get());
            }
        }
        deleteExpiredFailures(userId, messageId);
        Optional<MailAiSummary> cached = summaries.find(userId, messageId);
        if (cached.isPresent()) {
            clearInitialClaim(userId, messageId);
            return InitialGeneration.cached(cached.get());
        }
        if (state.initialToken() != null && state.initialLeaseActive()) {
            return InitialGeneration.waiting(state.invocationVersion());
        }

        UUID token = UUID.randomUUID();
        long version = state.invocationVersion() + 1;
        jdbc.update("""
                UPDATE mail_ai_summary_generation_state
                SET invocation_version = ?,
                    initial_generation_token = ?,
                    initial_generation_expires_at = CURRENT_TIMESTAMP + (? * INTERVAL '1 second')
                WHERE user_id = ? AND message_id = ?
                """, version, token, INITIAL_LEASE_SECONDS, userId, messageId);
        return InitialGeneration.claimed(token, version);
    }

    @Transactional
    public void failInitial(UUID userId, UUID messageId, UUID token, long version, AiServiceException failure) {
        GenerationState state = lockState(userId, messageId);
        if (!token.equals(state.initialToken())) {
            return;
        }
        jdbc.update("""
                INSERT INTO mail_ai_summary_generation_failure (
                    user_id, message_id, invocation_version, error_code, error_message, http_status, expires_at
                ) VALUES (?, ?, ?, ?, ?, ?, CURRENT_TIMESTAMP + (? * INTERVAL '1 second'))
                ON CONFLICT (user_id, message_id, invocation_version) DO NOTHING
                """, userId, messageId, version, failure.code(), failure.publicMessage(), failure.status().value(),
                FAILURE_OBSERVATION_SECONDS);
        releaseInitial(userId, messageId, token);
    }

    @Transactional
    public Optional<MailAiSummary> completeInitial(UUID userId, UUID messageId, UUID token, long version,
            MailAiSummary summary) {
        GenerationState state = lockState(userId, messageId);
        if (!token.equals(state.initialToken())) {
            return summaries.find(userId, messageId);
        }
        if (version != state.invocationVersion()) {
            Optional<MailAiSummary> current = summaries.find(userId, messageId);
            MailAiSummary result = current.orElseGet(() -> summaries.upsert(summary));
            clearInitialClaim(userId, messageId);
            return Optional.of(result);
        }
        MailAiSummary saved = summaries.upsert(summary);
        clearInitialClaim(userId, messageId);
        return Optional.of(saved);
    }

    @Transactional
    public long beginRegeneration(UUID userId, UUID messageId) {
        ensureState(userId, messageId);
        return jdbc.query("""
                UPDATE mail_ai_summary_generation_state
                SET invocation_version = invocation_version + 1
                WHERE user_id = ? AND message_id = ?
                RETURNING invocation_version
                """, (rs, rowNum) -> rs.getLong("invocation_version"), userId, messageId).getFirst();
    }

    @Transactional
    public Optional<MailAiSummary> completeRegeneration(UUID userId, UUID messageId, long version,
            MailAiSummary summary) {
        GenerationState state = lockState(userId, messageId);
        if (version != state.invocationVersion()) {
            return summaries.find(userId, messageId);
        }
        return Optional.of(summaries.upsert(summary));
    }

    @Transactional
    public void releaseInitial(UUID userId, UUID messageId, UUID token) {
        jdbc.update("""
                UPDATE mail_ai_summary_generation_state
                SET initial_generation_token = NULL, initial_generation_expires_at = NULL
                WHERE user_id = ? AND message_id = ? AND initial_generation_token = ?
                """, userId, messageId, token);
    }

    private void ensureState(UUID userId, UUID messageId) {
        jdbc.update("""
                INSERT INTO mail_ai_summary_generation_state (user_id, message_id)
                VALUES (?, ?)
                ON CONFLICT (user_id, message_id) DO NOTHING
                """, userId, messageId);
    }

    private GenerationState lockState(UUID userId, UUID messageId) {
        return jdbc.query("""
                SELECT invocation_version, initial_generation_token,
                       initial_generation_expires_at > CURRENT_TIMESTAMP AS initial_lease_active
                FROM mail_ai_summary_generation_state
                WHERE user_id = ? AND message_id = ?
                FOR UPDATE
                """, (rs, rowNum) -> new GenerationState(
                        rs.getLong("invocation_version"),
                        rs.getObject("initial_generation_token", UUID.class),
                        rs.getBoolean("initial_lease_active")), userId, messageId).getFirst();
    }

    private Optional<AiServiceException> findFailure(UUID userId, UUID messageId, long version) {
        return jdbc.query("""
                SELECT error_code, error_message, http_status
                FROM mail_ai_summary_generation_failure
                WHERE user_id = ? AND message_id = ? AND invocation_version = ?
                  AND expires_at > CURRENT_TIMESTAMP
                """, (rs, rowNum) -> new AiServiceException(
                        rs.getString("error_code"),
                        rs.getString("error_message"),
                        HttpStatus.valueOf(rs.getInt("http_status"))), userId, messageId, version).stream().findFirst();
    }

    private void deleteExpiredFailures(UUID userId, UUID messageId) {
        jdbc.update("""
                DELETE FROM mail_ai_summary_generation_failure
                WHERE user_id = ? AND message_id = ? AND expires_at <= CURRENT_TIMESTAMP
                """, userId, messageId);
    }

    private void clearInitialClaim(UUID userId, UUID messageId) {
        jdbc.update("""
                UPDATE mail_ai_summary_generation_state
                SET initial_generation_token = NULL, initial_generation_expires_at = NULL
                WHERE user_id = ? AND message_id = ?
                """, userId, messageId);
    }

    private record GenerationState(long invocationVersion, UUID initialToken, boolean initialLeaseActive) {
    }

    public record InitialGeneration(Status status, MailAiSummary cached, UUID token, long version,
            AiServiceException failure) {
        static InitialGeneration cached(MailAiSummary summary) {
            return new InitialGeneration(Status.CACHED, summary, null, 0, null);
        }

        static InitialGeneration waiting(long version) {
            return new InitialGeneration(Status.WAITING, null, null, version, null);
        }

        static InitialGeneration claimed(UUID token, long version) {
            return new InitialGeneration(Status.CLAIMED, null, token, version, null);
        }

        static InitialGeneration failed(long version, AiServiceException failure) {
            return new InitialGeneration(Status.FAILED, null, null, version, failure);
        }

        public enum Status {
            CACHED,
            WAITING,
            CLAIMED,
            FAILED
        }
    }
}
