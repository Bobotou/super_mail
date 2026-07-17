package com.supermail.provider.imap;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ImapSmtpConnectionSettingsTest {
    @Test
    void rejectsNonTlsPorts() {
        assertThatThrownBy(() -> new ImapSmtpConnectionSettings(
                "imap.example.com", 143, "smtp.example.com", 587))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
