package com.supermail.provider.imap;

public record OutboundMessage(String fromAddress, String toAddress, String ccAddress, String bccAddress,
        String subject, String bodyText, String bodyHtml) {
}
