package com.supermail.message;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.MailAccountService;
import com.supermail.provider.imap.ImapSmtpProviderAdapter;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MailboxSyncService {
    private final MailAccountRepository accounts;
    private final MailAccountService accountService;
    private final ImapSmtpProviderAdapter adapter;
    private final MailMessageRepository messages;

    public MailboxSyncService(MailAccountRepository accounts, MailAccountService accountService,
            ImapSmtpProviderAdapter adapter, MailMessageRepository messages) {
        this.accounts = accounts;
        this.accountService = accountService;
        this.adapter = adapter;
        this.messages = messages;
    }

    @Transactional
    public MessageSyncResult syncInbox(UUID userId, UUID accountId) {
        MailAccount account = accounts.findById(userId, accountId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "邮箱账号不存在。"));
        var credentials = accountService.decryptImapCredentialsForConnection(account);
        var inbound = adapter.readInbox(credentials.settings(), credentials, 100);
        inbound.forEach(message -> messages.upsertInbox(MailMessage.inbox(accountId, message.providerUid(),
                message.fromAddress(), message.toAddresses(), message.subject(), message.bodyText(),
                message.bodyHtml(), message.receivedAt(), message.isRead())));
        return new MessageSyncResult("COMPLETED", inbound.size());
    }
}
