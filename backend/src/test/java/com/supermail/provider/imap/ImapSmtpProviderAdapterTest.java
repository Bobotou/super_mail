package com.supermail.provider.imap;

import com.supermail.account.ImapSmtpCredentials;
import com.supermail.provider.ProviderConnectionException;
import jakarta.mail.AuthenticationFailedException;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;

class ImapSmtpProviderAdapterTest {
    private final ImapSmtpConnectionSettings settings = new ImapSmtpConnectionSettings(
            "imap.example.com", 993, "smtp.example.com", 465);
    private final ImapSmtpCredentials credentials = new ImapSmtpCredentials("alice", "app-password");

    @Test
    void mapsAuthenticationFailureWithoutLeakingCredentials() {
        ImapSmtpProviderAdapter adapter = new ImapSmtpProviderAdapter((connectionSettings, ignoredCredentials) -> {
            throw new AuthenticationFailedException("authentication rejected");
        });

        assertThatThrownBy(() -> adapter.validate(settings, credentials))
                .isInstanceOf(ProviderConnectionException.class)
                .hasMessage("无法通过邮箱服务商认证。")
                .hasMessageNotContaining("alice")
                .hasMessageNotContaining("app-password");
    }

    @Test
    void returnsProviderFolderIdentifiersAndNames() {
        ImapSmtpProviderAdapter adapter = new ImapSmtpProviderAdapter(new MailProtocolClient() {
            @Override
            public void validate(ImapSmtpConnectionSettings ignoredSettings, ImapSmtpCredentials ignoredCredentials) {
            }

            @Override
            public List<DiscoveredFolder> discoverFolders(ImapSmtpConnectionSettings ignoredSettings,
                    ImapSmtpCredentials ignoredCredentials) {
                return List.of(new DiscoveredFolder("INBOX", "Inbox"), new DiscoveredFolder("Sent", "Sent"));
            }
        });

        assertThat(adapter.discoverFolders(settings, credentials))
                .containsExactly(new DiscoveredFolder("INBOX", "Inbox"), new DiscoveredFolder("Sent", "Sent"));
    }

    @Test
    void delegatesInboxReadsAndPlainTextSends() {
        InboundMessage inbound = new InboundMessage(7L, "sender@example.com", "alice@example.com",
                "主题", "正文", "<p>正文</p>", java.time.Instant.parse("2026-07-15T09:00:00Z"), false);
        OutboundMessage outbound = new OutboundMessage("alice@example.com", "receiver@example.com", "", "",
                "问候", "你好", "");
        boolean[] sent = { false };
        ImapSmtpProviderAdapter adapter = new ImapSmtpProviderAdapter(new MailProtocolClient() {
            @Override
            public void validate(ImapSmtpConnectionSettings ignoredSettings, ImapSmtpCredentials ignoredCredentials) {
            }

            @Override
            public List<InboundMessage> readInbox(ImapSmtpConnectionSettings ignoredSettings,
                    ImapSmtpCredentials ignoredCredentials, int limit) {
                assertThat(limit).isEqualTo(100);
                return List.of(inbound);
            }

            @Override
            public void send(ImapSmtpConnectionSettings ignoredSettings, ImapSmtpCredentials ignoredCredentials,
                    OutboundMessage message) {
                assertThat(message).isEqualTo(outbound);
                sent[0] = true;
            }
        });

        assertThat(adapter.readInbox(settings, credentials, 100)).containsExactly(inbound);
        adapter.send(settings, credentials, outbound);
        assertThat(sent[0]).isTrue();
    }
}
