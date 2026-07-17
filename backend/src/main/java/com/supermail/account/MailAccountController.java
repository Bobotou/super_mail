package com.supermail.account;

import com.supermail.account.dto.AddImapAccountRequest;
import com.supermail.auth.AuthRepository;
import com.supermail.common.api.AuthException;
import com.supermail.provider.imap.ImapSmtpConnectionSettings;
import com.supermail.sync.FolderSyncResult;
import com.supermail.sync.FolderSyncService;
import com.supermail.message.MailboxSyncService;
import com.supermail.message.MessageSyncResult;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class MailAccountController {
    private final MailAccountService service;
    private final AuthRepository users;
    private final FolderSyncService folderSyncService;
    private final MailboxSyncService mailboxSyncService;

    public MailAccountController(MailAccountService service, AuthRepository users, FolderSyncService folderSyncService,
            MailboxSyncService mailboxSyncService) {
        this.service = service;
        this.users = users;
        this.folderSyncService = folderSyncService;
        this.mailboxSyncService = mailboxSyncService;
    }

    @GetMapping
    List<MailAccountResponse> list(Authentication authentication) {
        return service.listAccounts(currentUserId(authentication));
    }

    @PostMapping("/imap")
    @ResponseStatus(HttpStatus.CREATED)
    MailAccountResponse addImap(@Valid @RequestBody AddImapAccountRequest request, Authentication authentication) {
        return service.addImapAccount(currentUserId(authentication),
                new AddImapAccountCommand(request.email(), request.username(), request.password(),
                        new ImapSmtpConnectionSettings(request.imapHost(), request.imapPort(), request.smtpHost(), request.smtpPort())));
    }

    @PostMapping("/{accountId}/sync")
    FolderSyncResult sync(@PathVariable java.util.UUID accountId, Authentication authentication) {
        return folderSyncService.sync(currentUserId(authentication), accountId);
    }

    @PostMapping("/{accountId}/messages/sync")
    MessageSyncResult syncMessages(@PathVariable java.util.UUID accountId, Authentication authentication) {
        return mailboxSyncService.syncInbox(currentUserId(authentication), accountId);
    }

    private java.util.UUID currentUserId(Authentication authentication) {
        return users.findByEmail(authentication.getName()).orElseThrow(AuthException::new).id();
    }
}
