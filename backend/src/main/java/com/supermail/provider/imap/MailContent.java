package com.supermail.provider.imap;

record MailContent(String bodyText, String bodyHtml) {
    static MailContent empty() {
        return new MailContent("", "");
    }

    MailContent merge(MailContent other) {
        return new MailContent(bodyText.isBlank() ? other.bodyText : bodyText,
                bodyHtml.isBlank() ? other.bodyHtml : bodyHtml);
    }
}
