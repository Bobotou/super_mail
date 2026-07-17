package com.supermail.account;

import com.supermail.common.crypto.AesGcmEnvelopeEncryptor;
import com.supermail.common.crypto.EnvelopeEncryptor;
import com.supermail.provider.imap.ImapSmtpConnectionSettings;
import com.supermail.provider.imap.ImapSmtpProviderAdapter;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.mock;

@ExtendWith(MockitoExtension.class)
class MailAccountServiceTest {
    private final EnvelopeEncryptor encryptor = new AesGcmEnvelopeEncryptor(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "v1");

    @Mock
    private MailAccountRepository repository;

    @Captor
    private ArgumentCaptor<MailAccount> accountCaptor;

    @Test
    void encryptsImapCredentialsBeforePersistingThem() {
        ImapSmtpProviderAdapter adapter = mock(ImapSmtpProviderAdapter.class);
        MailAccountService service = new MailAccountService(repository, encryptor, adapter);
        UUID userId = UUID.randomUUID();
        when(repository.insert(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MailAccountResponse response = service.addImapAccount(userId,
                new AddImapAccountCommand("alice@example.com", "alice", "app-password",
                        new ImapSmtpConnectionSettings("imap.example.com", 993, "smtp.example.com", 465)));

        ImapSmtpConnectionSettings settings = new ImapSmtpConnectionSettings("imap.example.com", 993, "smtp.example.com", 465);
        verify(adapter).validate(settings, new ImapSmtpCredentials("alice", "app-password", settings));
        verify(repository).insert(accountCaptor.capture());
        MailAccount persisted = accountCaptor.getValue();
        assertThat(persisted.status()).isEqualTo(AccountStatus.ACTIVE);
        assertThat(persisted.encryptedSecret()).doesNotContain("alice").doesNotContain("app-password");
        assertThat(service.decryptImapCredentialsForConnection(persisted))
                .isEqualTo(new ImapSmtpCredentials("alice", "app-password", settings));
        assertThat(response).isEqualTo(MailAccountResponse.from(persisted));
    }
}
