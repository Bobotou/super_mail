package com.supermail.account;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supermail.common.crypto.EnvelopeEncryptor;
import com.supermail.provider.imap.ImapSmtpProviderAdapter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class MailAccountService {
    private final MailAccountRepository repository;
    private final EnvelopeEncryptor encryptor;
    private final ObjectMapper objectMapper;
    private final ImapSmtpProviderAdapter providerAdapter;
    private final EncryptedValueCodec encryptedValueCodec = new EncryptedValueCodec();

    @Autowired
    public MailAccountService(MailAccountRepository repository, EnvelopeEncryptor encryptor,
            ImapSmtpProviderAdapter providerAdapter, ObjectMapper objectMapper) {
        this.repository = repository;
        this.encryptor = encryptor;
        this.providerAdapter = providerAdapter;
        this.objectMapper = objectMapper;
    }

    MailAccountService(MailAccountRepository repository, EnvelopeEncryptor encryptor, ImapSmtpProviderAdapter providerAdapter) {
        this(repository, encryptor, providerAdapter, new ObjectMapper());
    }

    public MailAccountResponse addImapAccount(UUID userId, AddImapAccountCommand command) {
        UUID accountId = UUID.randomUUID();
        ImapSmtpCredentials credentials = new ImapSmtpCredentials(command.username(), command.password(), command.settings());
        providerAdapter.validate(command.settings(), credentials);
        String serialized = serialize(credentials);
        String encryptedSecret = encryptedValueCodec.encode(encryptor.encrypt(
                serialized.getBytes(StandardCharsets.UTF_8), context(accountId)));
        MailAccount account = new MailAccount(accountId, userId, ProviderType.IMAP_SMTP,
                command.email().trim().toLowerCase(java.util.Locale.ROOT), AccountStatus.ACTIVE, encryptedSecret);
        return MailAccountResponse.from(repository.insert(account));
    }

    public List<MailAccountResponse> listAccounts(UUID userId) {
        return repository.findAllByUserId(userId).stream().map(MailAccountResponse::from).toList();
    }

    public ImapSmtpCredentials decryptImapCredentialsForConnection(MailAccount account) {
        byte[] plaintext = encryptor.decrypt(encryptedValueCodec.decode(account.encryptedSecret()), context(account.id()));
        try {
            return objectMapper.readValue(plaintext, ImapSmtpCredentials.class);
        } catch (IOException exception) {
            throw new IllegalStateException("无法读取邮箱账号凭据", exception);
        }
    }

    private String serialize(ImapSmtpCredentials credentials) {
        try {
            return objectMapper.writeValueAsString(credentials);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("无法序列化邮箱账号凭据", exception);
        }
    }

    private static String context(UUID accountId) {
        return "account:" + accountId;
    }
}
