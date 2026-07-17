package com.supermail.sync;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.MailAccountService;
import com.supermail.mailfolder.MailFolder;
import com.supermail.mailfolder.MailFolderRepository;
import com.supermail.provider.imap.ImapSmtpProviderAdapter;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FolderSyncService {
    private final MailAccountRepository accounts;
    private final MailAccountService accountService;
    private final ImapSmtpProviderAdapter adapter;
    private final MailFolderRepository folders;

    public FolderSyncService(MailAccountRepository accounts, MailAccountService accountService,
            ImapSmtpProviderAdapter adapter, MailFolderRepository folders) {
        this.accounts = accounts;
        this.accountService = accountService;
        this.adapter = adapter;
        this.folders = folders;
    }

    @Transactional
    public FolderSyncResult sync(UUID userId, UUID accountId) {
        MailAccount account = accounts.findById(userId, accountId).orElseThrow();
        var credentials = accountService.decryptImapCredentialsForConnection(account);
        var discovered = adapter.discoverFolders(credentials.settings(), credentials);
        var persisted = discovered.stream().map(folder -> MailFolder.newFolder(accountId, folder.providerId(), folder.name())).toList();
        folders.replaceForAccount(accountId, persisted);
        return new FolderSyncResult("COMPLETED", persisted.size());
    }
}
