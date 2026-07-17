package com.supermail.message.dto;

import com.supermail.message.MailFolderType;
import com.supermail.message.MailMessage;
import com.supermail.provider.imap.MailHeaderDecoder;
import java.time.Instant;
import java.util.UUID;

public record MailMessageSummary(UUID id, UUID accountId, MailFolderType folder, String fromAddress,
        String toAddresses, String subject, Instant occurredAt, boolean isRead) {
    public static MailMessageSummary from(MailMessage message) {
        return new MailMessageSummary(message.id(), message.accountId(), message.folder(),
                MailHeaderDecoder.decodeAddresses(message.fromAddress()),
                MailHeaderDecoder.decodeAddresses(message.toAddresses()),
                MailHeaderDecoder.decodeText(message.subject()),
                message.receivedAt() == null ? message.sentAt() : message.receivedAt(), message.isRead());
    }
}
