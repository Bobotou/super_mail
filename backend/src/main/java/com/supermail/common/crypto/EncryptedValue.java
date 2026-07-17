package com.supermail.common.crypto;

import java.util.Objects;

public record EncryptedValue(String keyVersion, byte[] iv, byte[] ciphertext) {
    public EncryptedValue {
        keyVersion = Objects.requireNonNull(keyVersion, "keyVersion 不能为空");
        iv = Objects.requireNonNull(iv, "iv 不能为空").clone();
        ciphertext = Objects.requireNonNull(ciphertext, "ciphertext 不能为空").clone();
    }

    @Override
    public byte[] iv() {
        return iv.clone();
    }

    @Override
    public byte[] ciphertext() {
        return ciphertext.clone();
    }

    @Override
    public String toString() {
        return "EncryptedValue[keyVersion=" + keyVersion + ", iv=<redacted>, ciphertext=<redacted>]";
    }
}
