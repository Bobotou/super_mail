package com.supermail.provider.imap;

import com.supermail.account.ImapSmtpCredentials;
import jakarta.mail.MessagingException;
import java.util.List;

@FunctionalInterface
interface MailProtocolClient {
    void validate(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials) throws MessagingException;

    default List<DiscoveredFolder> discoverFolders(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials)
            throws MessagingException {
        throw new UnsupportedOperationException("暂不支持文件夹发现");
    }

    default List<InboundMessage> readInbox(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials,
            int limit) throws MessagingException {
        throw new UnsupportedOperationException("暂不支持邮件读取");
    }

    default void send(ImapSmtpConnectionSettings settings, ImapSmtpCredentials credentials,
            OutboundMessage message) throws MessagingException {
        throw new UnsupportedOperationException("暂不支持邮件发送");
    }
}
