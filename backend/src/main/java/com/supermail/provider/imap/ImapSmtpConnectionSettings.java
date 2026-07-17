package com.supermail.provider.imap;

import java.util.Objects;

public record ImapSmtpConnectionSettings(String imapHost, int imapPort, String smtpHost, int smtpPort) {
    public ImapSmtpConnectionSettings {
        imapHost = requiredHost(imapHost, "imapHost");
        smtpHost = requiredHost(smtpHost, "smtpHost");
        if (imapPort != 993 || smtpPort != 465) {
            throw new IllegalArgumentException("仅支持隐式 TLS 的 IMAP 和 SMTP 端口");
        }
    }

    private static String requiredHost(String host, String field) {
        String value = Objects.requireNonNull(host, field + " 不能为空").trim();
        if (value.isEmpty()) {
            throw new IllegalArgumentException(field + " 不能为空");
        }
        return value;
    }
}
