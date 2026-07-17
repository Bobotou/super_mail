package com.supermail.common.crypto;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmEnvelopeEncryptorTest {
    private final EnvelopeEncryptor encryptor = new AesGcmEnvelopeEncryptor(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "v1");

    @Test
    void decryptsOnlyWithTheOriginalContext() {
        EncryptedValue value = encryptor.encrypt("smtp-password".getBytes(StandardCharsets.UTF_8), "account:123");

        assertThat(encryptor.decrypt(value, "account:123")).isEqualTo("smtp-password".getBytes(StandardCharsets.UTF_8));
        assertThatThrownBy(() -> encryptor.decrypt(value, "account:456"))
                .isInstanceOf(SecretDecryptionException.class);
    }

    @Test
    void usesAFreshIvForEveryEncryption() {
        EncryptedValue first = encryptor.encrypt("same".getBytes(StandardCharsets.UTF_8), "account:123");
        EncryptedValue second = encryptor.encrypt("same".getBytes(StandardCharsets.UTF_8), "account:123");

        assertThat(first.iv()).isNotEqualTo(second.iv());
    }
}
