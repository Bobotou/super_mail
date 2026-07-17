package com.supermail.message;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.ProviderType;
import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import java.time.Instant;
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
class MailMessageRepositoryIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private AuthRepository users;
    @Autowired private MailAccountRepository accounts;
    @Autowired private MailMessageRepository messages;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void upsertsInboxMessagesAndScopesReadsToTheirOwner() {
        User owner = users.insert(User.newUser("message-owner@example.com", "hash"));
        User stranger = users.insert(User.newUser("message-stranger@example.com", "hash"));
        MailAccount account = accounts.insert(MailAccount.newAccount(owner.id(), ProviderType.IMAP_SMTP,
                "mail@example.com", "ciphertext"));
        MailMessage original = MailMessage.inbox(account.id(), 9L, "sender@example.com", "owner@example.com",
                "原始主题", "原始正文", "<p>原始正文</p>", Instant.parse("2026-07-15T09:00:00Z"), false);

        messages.upsertInbox(original);
        messages.upsertInbox(original.withContent("更新后的主题", "更新后的正文", "<table><tr><td>更新后的正文</td></tr></table>", true));

        assertThat(messages.listByUser(owner.id(), MailFolderType.INBOX, account.id()))
                .singleElement()
                .extracting(MailMessage::subject, MailMessage::bodyText, MailMessage::bodyHtml, MailMessage::isRead)
                .containsExactly("更新后的主题", "更新后的正文", "<table><tr><td>更新后的正文</td></tr></table>", true);
        assertThat(messages.findByIdForUser(stranger.id(), original.id())).isEmpty();
    }
}
