package com.supermail.provider;

import com.supermail.account.ImapSmtpCredentials;
import com.supermail.account.ProviderType;
import com.supermail.provider.imap.ImapSmtpConnectionSettings;

public interface MailProviderAdapter {
    ProviderType type();

    void validate(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials);
}
