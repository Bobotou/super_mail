package com.supermail.message;

import java.time.Instant;
import java.util.UUID;

public record MailMessage(UUID id, UUID accountId, MailFolderType folder, Long providerUid,
        String fromAddress, String toAddresses, String subject, String bodyText,
        String bodyHtml,
        Instant sentAt, Instant receivedAt, boolean isRead) {
    public static MailMessage inbox(UUID accountId, long providerUid, String fromAddress, String toAddresses,
            String subject, String bodyText, String bodyHtml, Instant receivedAt, boolean isRead) {
        return new MailMessage(UUID.randomUUID(), accountId, MailFolderType.INBOX, providerUid,
                fromAddress, toAddresses, subject, bodyText, bodyHtml, null, receivedAt, isRead);
    }

    public static MailMessage sent(UUID accountId, String fromAddress, String toAddresses, String subject,
            String bodyText, String bodyHtml, Instant sentAt) {
        return new MailMessage(UUID.randomUUID(), accountId, MailFolderType.SENT, null,
                fromAddress, toAddresses, subject, bodyText, bodyHtml, sentAt, null, true);
    }

    public MailMessage withContent(String subject, String bodyText, String bodyHtml, boolean isRead) {
        return new MailMessage(id, accountId, folder, providerUid, fromAddress, toAddresses,
                subject, bodyText, bodyHtml, sentAt, receivedAt, isRead);
    }
}
