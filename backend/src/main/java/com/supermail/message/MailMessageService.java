package com.supermail.message;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.MailAccountService;
import com.supermail.message.dto.MailMessageDetail;
import com.supermail.message.dto.MailMessageSummary;
import com.supermail.message.dto.SendMailRequest;
import com.supermail.provider.imap.ImapSmtpProviderAdapter;
import com.supermail.provider.imap.OutboundMessage;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class MailMessageService {
    private final MailMessageRepository messages;
    private final MailAccountRepository accounts;
    private final MailAccountService accountService;
    private final ImapSmtpProviderAdapter adapter;

    public MailMessageService(MailMessageRepository messages, MailAccountRepository accounts,
            MailAccountService accountService, ImapSmtpProviderAdapter adapter) {
        this.messages = messages;
        this.accounts = accounts;
        this.accountService = accountService;
        this.adapter = adapter;
    }

    public List<MailMessageSummary> list(UUID userId, MailFolderType folder, UUID accountId) {
        return messages.listByUser(userId, folder, accountId).stream().map(MailMessageSummary::from).toList();
    }

    public MailMessageDetail detail(UUID userId, UUID messageId) {
        return messages.findByIdForUser(userId, messageId).map(MailMessageDetail::from)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "邮件不存在。"));
    }

    public MailMessageSummary send(UUID userId, SendMailRequest request) {
        MailAccount account = accounts.findById(userId, request.accountId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "邮箱账号不存在。"));
        var credentials = accountService.decryptImapCredentialsForConnection(account);
        adapter.send(credentials.settings(), credentials,
                new OutboundMessage(account.email(), request.to(), request.cc(), request.bcc(), request.subject(),
                        request.bodyText(), request.bodyHtml()));
        return MailMessageSummary.from(messages.insertSent(MailMessage.sent(account.id(), account.email(), request.to(),
                request.subject(), request.bodyText(), request.bodyHtml(), Instant.now())));
    }
}
