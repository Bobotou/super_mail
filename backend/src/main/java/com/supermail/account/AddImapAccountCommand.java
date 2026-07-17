package com.supermail.account;

import com.supermail.provider.imap.ImapSmtpConnectionSettings;

public record AddImapAccountCommand(String email, String username, String password, ImapSmtpConnectionSettings settings) {
}
