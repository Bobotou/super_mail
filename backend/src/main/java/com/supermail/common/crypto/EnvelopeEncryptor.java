package com.supermail.common.crypto;

public interface EnvelopeEncryptor {
    EncryptedValue encrypt(byte[] plaintext, String context);

    byte[] decrypt(EncryptedValue encryptedValue, String context);
}
