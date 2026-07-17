package com.supermail.ai.summary;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.ProviderType;
import com.supermail.ai.client.AiServiceException;
import com.supermail.ai.summary.dto.MailSummaryResponse;
import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import com.supermail.message.MailMessage;
import com.supermail.message.MailMessageRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@Testcontainers
class MailSummaryConcurrencyIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private AuthRepository users;
    @Autowired private MailAccountRepository accounts;
    @Autowired private MailMessageRepository messages;
    @Autowired private MailAiSummaryRepository summaries;
    @Autowired private MailSummaryGenerationRepository generations;
    @Autowired private JdbcTemplate jdbc;
    @Autowired private MailSummaryService service;
    @MockitoBean private MailSummaryAgent agent;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void concurrentInitialGenerationCallsModelOnceAndSharesCachedResult() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch firstModelCallEntered = new CountDownLatch(1);
        CountDownLatch secondModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseFirstModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            int call = modelCalls.incrementAndGet();
            if (call == 1) {
                firstModelCallEntered.countDown();
                releaseFirstModelCall.await(5, TimeUnit.SECONDS);
            } else {
                secondModelCallEntered.countDown();
            }
            return generated("shared");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            MailSummaryService firstInstance = serviceInstance();
            MailSummaryService secondInstance = serviceInstance();
            Future<MailSummaryResponse> first = executor.submit(
                    () -> firstInstance.generate(owner.id(), message.id(), false));
            assertThat(firstModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            Future<MailSummaryResponse> second = executor.submit(
                    () -> secondInstance.generate(owner.id(), message.id(), false));
            assertThat(secondModelCallEntered.await(1, TimeUnit.SECONDS))
                    .as("the concurrent follower must wait for the first generated cache")
                    .isFalse();

            releaseFirstModelCall.countDown();
            assertThat(first.get(5, TimeUnit.SECONDS).overview()).isEqualTo("shared");
            assertThat(second.get(5, TimeUnit.SECONDS).overview()).isEqualTo("shared");
            assertThat(modelCalls).hasValue(1);
        } finally {
            releaseFirstModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void olderRegenerationFinishingLastCannotOverwriteNewerInvocation() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        summaries.upsert(summary(owner.id(), message.id(), "cached"));
        CountDownLatch firstModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseFirstModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            int call = modelCalls.incrementAndGet();
            if (call == 1) {
                firstModelCallEntered.countDown();
                releaseFirstModelCall.await(5, TimeUnit.SECONDS);
                return generated("older-invocation");
            }
            return generated("newer-invocation");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> older = executor.submit(() -> service.generate(owner.id(), message.id(), true));
            assertThat(firstModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            Future<MailSummaryResponse> newer = executor.submit(() -> service.generate(owner.id(), message.id(), true));
            assertThat(newer.get(5, TimeUnit.SECONDS).overview()).isEqualTo("newer-invocation");
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("newer-invocation");

            releaseFirstModelCall.countDown();
            assertThat(older.get(5, TimeUnit.SECONDS).overview()).isEqualTo("newer-invocation");
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("newer-invocation");
            assertThat(modelCalls).hasValue(2);
        } finally {
            releaseFirstModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void generationForAnotherUserDoesNotWaitOnBlockedModelCall() throws Exception {
        User blockedOwner = user();
        MailMessage blockedMessage = messageFor(blockedOwner);
        User independentOwner = user();
        MailMessage independentMessage = messageFor(independentOwner);
        CountDownLatch blockedModelCallEntered = new CountDownLatch(1);
        CountDownLatch independentModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseBlockedModelCall = new CountDownLatch(1);
        when(agent.summarize(any(), any())).thenAnswer(invocation -> {
            UUID userId = invocation.getArgument(0);
            if (userId.equals(blockedOwner.id())) {
                blockedModelCallEntered.countDown();
                releaseBlockedModelCall.await(5, TimeUnit.SECONDS);
                return generated("blocked-user");
            }
            independentModelCallEntered.countDown();
            return generated("independent-user");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> blocked = executor.submit(
                    () -> serviceInstance().generate(blockedOwner.id(), blockedMessage.id(), false));
            assertThat(blockedModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            Future<MailSummaryResponse> independent = executor.submit(
                    () -> serviceInstance().generate(independentOwner.id(), independentMessage.id(), false));
            assertThat(independentModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(independent.get(2, TimeUnit.SECONDS).overview()).isEqualTo("independent-user");

            releaseBlockedModelCall.countDown();
            assertThat(blocked.get(5, TimeUnit.SECONDS).overview()).isEqualTo("blocked-user");
        } finally {
            releaseBlockedModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void failedInitialGenerationIsSharedWithFollowerAndNextRequestCanRetry() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch leaderModelCallEntered = new CountDownLatch(1);
        CountDownLatch followerStarted = new CountDownLatch(1);
        CountDownLatch releaseLeaderModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            if (modelCalls.incrementAndGet() == 1) {
                leaderModelCallEntered.countDown();
                releaseLeaderModelCall.await(5, TimeUnit.SECONDS);
                throw new AiServiceException("AI_TIMEOUT", "stable timeout", HttpStatus.GATEWAY_TIMEOUT);
            }
            return generated("recovered");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> leader = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(leaderModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();
            Future<MailSummaryResponse> follower = executor.submit(() -> {
                followerStarted.countDown();
                return serviceInstance().generate(owner.id(), message.id(), false);
            });
            assertThat(followerStarted.await(2, TimeUnit.SECONDS)).isTrue();
            Thread.sleep(200);

            releaseLeaderModelCall.countDown();
            AiServiceException leaderFailure = aiFailure(leader);
            AiServiceException followerFailure = aiFailure(follower);
            assertThat(followerFailure.code()).isEqualTo(leaderFailure.code()).isEqualTo("AI_TIMEOUT");
            assertThat(followerFailure.publicMessage()).isEqualTo(leaderFailure.publicMessage()).isEqualTo("stable timeout");
            assertThat(followerFailure.status()).isEqualTo(leaderFailure.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
            assertThat(modelCalls).hasValue(1);
            assertThat(jdbc.queryForObject("""
                    SELECT COUNT(*)
                    FROM mail_ai_summary_generation_failure
                    WHERE user_id = ? AND message_id = ?
                      AND error_code = 'AI_TIMEOUT'
                      AND error_message = 'stable timeout'
                      AND http_status = 504
                      AND expires_at > completed_at
                    """, Integer.class, owner.id(), message.id())).isEqualTo(1);

            assertThat(service.generate(owner.id(), message.id(), false).overview()).isEqualTo("recovered");
            assertThat(modelCalls).hasValue(2);
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("recovered");
        } finally {
            releaseLeaderModelCall.countDown();
            executor.shutdownNow();
        }
    }

    private static AiServiceException aiFailure(Future<MailSummaryResponse> future) throws Exception {
        try {
            future.get(5, TimeUnit.SECONDS);
            throw new AssertionError("expected AI generation to fail");
        } catch (ExecutionException exception) {
            assertThat(exception.getCause()).isInstanceOf(AiServiceException.class);
            return (AiServiceException) exception.getCause();
        }
    }

    @Test
    void failedRegenerationKeepsPreviousCache() {
        User owner = user();
        MailMessage message = messageFor(owner);
        summaries.upsert(summary(owner.id(), message.id(), "cached"));
        when(agent.summarize(eq(owner.id()), any()))
                .thenThrow(new AiServiceException("AI_TIMEOUT", "timeout", HttpStatus.GATEWAY_TIMEOUT));

        assertThatThrownBy(() -> service.generate(owner.id(), message.id(), true))
                .isInstanceOf(AiServiceException.class);

        assertThat(summaries.find(owner.id(), message.id()))
                .get().extracting(value -> value.summary().overview()).isEqualTo("cached");
    }

    @Test
    void initialLeaseIsBoundedByMaximumAiTimeoutPlusSafetyMargin() {
        User owner = user();
        MailMessage message = messageFor(owner);

        MailSummaryGenerationRepository.InitialGeneration claimed = generations.beginInitial(
                owner.id(), message.id(), null);
        Double leaseSeconds = jdbc.queryForObject("""
                SELECT EXTRACT(EPOCH FROM (initial_generation_expires_at - CURRENT_TIMESTAMP))
                FROM mail_ai_summary_generation_state
                WHERE user_id = ? AND message_id = ?
                """, Double.class, owner.id(), message.id());

        assertThat(leaseSeconds).isGreaterThan(190.0).isLessThanOrEqualTo(195.0);
        generations.releaseInitial(owner.id(), message.id(), claimed.token());
    }

    @Test
    void followerPollingStopsAtMonotonicDeadline() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch leaderModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseLeaderModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            modelCalls.incrementAndGet();
            leaderModelCallEntered.countDown();
            releaseLeaderModelCall.await(5, TimeUnit.SECONDS);
            return generated("leader-result");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> leader = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(leaderModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            MailSummaryService deadlineFollower = serviceInstance(
                    new MailSummaryWaitPolicy(Duration.ofMillis(150)));
            long startedAt = System.nanoTime();
            Future<MailSummaryResponse> follower = executor.submit(
                    () -> deadlineFollower.generate(owner.id(), message.id(), false));
            AiServiceException failure = aiFailure(follower);
            long elapsedMillis = Duration.ofNanos(System.nanoTime() - startedAt).toMillis();

            assertThat(failure.code()).isEqualTo("AI_SUMMARY_WAIT_TIMEOUT");
            assertThat(failure.publicMessage()).isEqualTo("等待 AI 邮件总结结果超时，请重试");
            assertThat(failure.status()).isEqualTo(HttpStatus.GATEWAY_TIMEOUT);
            assertThat(elapsedMillis).isBetween(100L, 2_000L);
            assertThat(modelCalls).hasValue(1);

            releaseLeaderModelCall.countDown();
            assertThat(leader.get(5, TimeUnit.SECONDS).overview()).isEqualTo("leader-result");
        } finally {
            releaseLeaderModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void expiredLeaseCanRecoverAndLateOldOwnerCannotOverwrite() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch oldOwnerModelCallEntered = new CountDownLatch(1);
        CountDownLatch recoveryModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseOldOwnerModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            if (modelCalls.incrementAndGet() == 1) {
                oldOwnerModelCallEntered.countDown();
                releaseOldOwnerModelCall.await(5, TimeUnit.SECONDS);
                return generated("stale-owner");
            }
            recoveryModelCallEntered.countDown();
            return generated("recovered-owner");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> oldOwner = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(oldOwnerModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(jdbc.update("""
                    UPDATE mail_ai_summary_generation_state
                    SET initial_generation_expires_at = CURRENT_TIMESTAMP - INTERVAL '1 second'
                    WHERE user_id = ? AND message_id = ?
                    """, owner.id(), message.id())).isEqualTo(1);

            Future<MailSummaryResponse> recovery = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(recoveryModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(recovery.get(5, TimeUnit.SECONDS).overview()).isEqualTo("recovered-owner");

            releaseOldOwnerModelCall.countDown();
            assertThat(oldOwner.get(5, TimeUnit.SECONDS).overview()).isEqualTo("recovered-owner");
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("recovered-owner");
            assertThat(modelCalls).hasValue(2);
        } finally {
            releaseOldOwnerModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void initialGenerationFinishingAfterRegenerationCannotOverwriteIt() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch initialModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseInitialModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            if (modelCalls.incrementAndGet() == 1) {
                initialModelCallEntered.countDown();
                releaseInitialModelCall.await(5, TimeUnit.SECONDS);
                return generated("initial");
            }
            return generated("regenerated");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> initial = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(initialModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            Future<MailSummaryResponse> regenerated = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), true));
            assertThat(regenerated.get(5, TimeUnit.SECONDS).overview()).isEqualTo("regenerated");

            releaseInitialModelCall.countDown();
            assertThat(initial.get(5, TimeUnit.SECONDS).overview()).isEqualTo("regenerated");
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("regenerated");
        } finally {
            releaseInitialModelCall.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void initialGenerationDoesNotStartThirdInvocationWhileRegenerationIsStillRunning() throws Exception {
        User owner = user();
        MailMessage message = messageFor(owner);
        CountDownLatch initialModelCallEntered = new CountDownLatch(1);
        CountDownLatch regenerationModelCallEntered = new CountDownLatch(1);
        CountDownLatch releaseInitialModelCall = new CountDownLatch(1);
        CountDownLatch releaseRegenerationModelCall = new CountDownLatch(1);
        AtomicInteger modelCalls = new AtomicInteger();
        when(agent.summarize(eq(owner.id()), any())).thenAnswer(invocation -> {
            int call = modelCalls.incrementAndGet();
            if (call == 1) {
                initialModelCallEntered.countDown();
                releaseInitialModelCall.await(5, TimeUnit.SECONDS);
                return generated("initial-fallback");
            }
            if (call == 2) {
                regenerationModelCallEntered.countDown();
                releaseRegenerationModelCall.await(5, TimeUnit.SECONDS);
            }
            return generated("regenerated");
        });

        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<MailSummaryResponse> initial = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), false));
            assertThat(initialModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();
            Future<MailSummaryResponse> regenerated = executor.submit(
                    () -> serviceInstance().generate(owner.id(), message.id(), true));
            assertThat(regenerationModelCallEntered.await(2, TimeUnit.SECONDS)).isTrue();

            releaseInitialModelCall.countDown();
            assertThat(initial.get(2, TimeUnit.SECONDS).overview()).isEqualTo("initial-fallback");
            assertThat(modelCalls).hasValue(2);

            releaseRegenerationModelCall.countDown();
            assertThat(regenerated.get(5, TimeUnit.SECONDS).overview()).isEqualTo("regenerated");
            assertThat(summaries.find(owner.id(), message.id()))
                    .get().extracting(value -> value.summary().overview()).isEqualTo("regenerated");
        } finally {
            releaseInitialModelCall.countDown();
            releaseRegenerationModelCall.countDown();
            executor.shutdownNow();
        }
    }

    private User user() {
        return users.insert(User.newUser("summary-concurrency-" + UUID.randomUUID() + "@example.com", "hash"));
    }

    private MailMessage messageFor(User user) {
        MailAccount account = accounts.insert(MailAccount.newAccount(user.id(), ProviderType.IMAP_SMTP,
                "mail-" + UUID.randomUUID() + "@example.com", "ciphertext"));
        MailMessage message = MailMessage.inbox(account.id(), 1L, "sender@example.com", "recipient@example.com",
                "Subject", "Body", "<p>Body</p>", Instant.now(), false);
        messages.upsertInbox(message);
        return message;
    }

    private MailSummaryService serviceInstance() {
        return new MailSummaryService(messages, summaries, generations, agent, new MailSummaryWaitPolicy());
    }

    private MailSummaryService serviceInstance(MailSummaryWaitPolicy waitPolicy) {
        return new MailSummaryService(messages, summaries, generations, agent, waitPolicy);
    }

    private static MailSummaryAgent.GeneratedSummary generated(String overview) {
        return new MailSummaryAgent.GeneratedSummary(
                new MailAiSummary.Content(overview, List.of("key"), List.of(), List.of(), List.of()),
                "test-model", false);
    }

    private static MailAiSummary summary(UUID userId, UUID messageId, String overview) {
        return new MailAiSummary(UUID.randomUUID(), userId, messageId,
                new MailAiSummary.Content(overview, List.of(), List.of(), List.of(), List.of()),
                "test-model", false, Instant.now());
    }
}
