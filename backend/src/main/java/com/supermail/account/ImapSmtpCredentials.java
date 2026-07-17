package com.supermail.account;

import com.supermail.provider.imap.ImapSmtpConnectionSettings;

public record ImapSmtpCredentials(String username, String password, ImapSmtpConnectionSettings settings) {
    public ImapSmtpCredentials(String username, String password) {
        this(username, password, null);
    }
}
