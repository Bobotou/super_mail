package com.supermail.provider.imap;

import java.time.Instant;

public record InboundMessage(long providerUid, String fromAddress, String toAddresses,
        String subject, String bodyText, String bodyHtml, Instant receivedAt, boolean isRead) {
}
