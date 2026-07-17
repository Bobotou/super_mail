package com.supermail.message.dto;

import com.supermail.message.MailFolderType;
import com.supermail.message.MailMessage;
import com.supermail.provider.imap.MailHeaderDecoder;
import java.time.Instant;
import java.util.UUID;

public record MailMessageDetail(UUID id, UUID accountId, MailFolderType folder, String fromAddress,
        String toAddresses, String subject, String bodyText, String bodyHtml, Instant occurredAt, boolean isRead) {
    public static MailMessageDetail from(MailMessage message) {
        return new MailMessageDetail(message.id(), message.accountId(), message.folder(),
                MailHeaderDecoder.decodeAddresses(message.fromAddress()),
                MailHeaderDecoder.decodeAddresses(message.toAddresses()),
                MailHeaderDecoder.decodeText(message.subject()), message.bodyText(), message.bodyHtml(),
                message.receivedAt() == null ? message.sentAt() : message.receivedAt(), message.isRead());
    }
}
