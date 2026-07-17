package com.supermail.ai.summary;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.ProviderType;
import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import com.supermail.message.MailMessage;
import com.supermail.message.MailMessageRepository;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@Testcontainers
class MailAiSummaryRepositoryIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private AuthRepository users;
    @Autowired private MailAccountRepository accounts;
    @Autowired private MailMessageRepository messages;
    @Autowired private MailAiSummaryRepository summaries;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void upsertsJsonSummaryPerUserAndMessageWithoutCrossUserLeakage() {
        User owner = users.insert(User.newUser("summary-owner@example.com", "hash"));
        User stranger = users.insert(User.newUser("summary-stranger@example.com", "hash"));
        MailAccount account = accounts.insert(MailAccount.newAccount(owner.id(), ProviderType.IMAP_SMTP,
                "mail@example.com", "ciphertext"));
        MailMessage message = MailMessage.inbox(account.id(), 1L, "sender@example.com", "mail@example.com",
                "Subject", "Body", "<p>Body</p>", Instant.now(), false);
        messages.upsertInbox(message);
        MailAiSummary initial = summary(owner.id(), message.id(), "first", "model-one", false);

        MailAiSummary created = summaries.upsert(initial);
        MailAiSummary updated = summaries.upsert(summary(owner.id(), message.id(), "second", "model-two", true));

        assertThat(created.id()).isEqualTo(initial.id());
        assertThat(created.summary().overview()).isEqualTo("first");
        assertThat(updated.id()).isEqualTo(initial.id());
        assertThat(updated.summary().overview()).isEqualTo("second");
        assertThat(updated.summary().keyPoints()).containsExactly("key point");
        assertThat(updated.model()).isEqualTo("model-two");
        assertThat(updated.sourceTruncated()).isTrue();
        assertThat(summaries.find(owner.id(), message.id())).contains(updated);
        assertThat(summaries.find(stranger.id(), message.id())).isEmpty();
    }

    private static MailAiSummary summary(UUID userId, UUID messageId, String overview, String model, boolean truncated) {
        return new MailAiSummary(UUID.randomUUID(), userId, messageId,
                new MailAiSummary.Content(overview, List.of("key point"),
                        List.of(new MailAiSummary.ActionItem("confirm", "未提及", "未提及")),
                        List.of("fact"), List.of("risk")),
                model, truncated, Instant.now());
    }
}
