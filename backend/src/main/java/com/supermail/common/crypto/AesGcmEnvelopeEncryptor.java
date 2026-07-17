package com.supermail.common.crypto;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

public final class AesGcmEnvelopeEncryptor implements EnvelopeEncryptor {
    private static final int KEY_LENGTH_BYTES = 32;
    private static final int IV_LENGTH_BYTES = 12;
    private static final int TAG_LENGTH_BITS = 128;

    private final SecretKeySpec key;
    private final String keyVersion;
    private final SecureRandom secureRandom = new SecureRandom();

    public AesGcmEnvelopeEncryptor(String base64Key, String keyVersion) {
        this.key = new SecretKeySpec(decodeKey(base64Key), "AES");
        this.keyVersion = Objects.requireNonNull(keyVersion, "keyVersion 不能为空");
    }

    @Override
    public EncryptedValue encrypt(byte[] plaintext, String context) {
        Objects.requireNonNull(plaintext, "plaintext 不能为空");
        byte[] iv = new byte[IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, iv));
            cipher.updateAAD(contextBytes(context));
            return new EncryptedValue(keyVersion, iv, cipher.doFinal(plaintext));
        } catch (GeneralSecurityException exception) {
            throw new IllegalStateException("无法加密密钥", exception);
        }
    }

    @Override
    public byte[] decrypt(EncryptedValue encryptedValue, String context) {
        Objects.requireNonNull(encryptedValue, "encryptedValue 不能为空");

        try {
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_LENGTH_BITS, encryptedValue.iv()));
            cipher.updateAAD(contextBytes(context));
            return cipher.doFinal(encryptedValue.ciphertext());
        } catch (GeneralSecurityException exception) {
            throw new SecretDecryptionException(exception);
        }
    }

    private static byte[] decodeKey(String base64Key) {
        Objects.requireNonNull(base64Key, "base64Key 不能为空");
        byte[] decoded = Base64.getDecoder().decode(base64Key);
        if (decoded.length != KEY_LENGTH_BYTES) {
            throw new IllegalArgumentException("AES-256 密钥必须是 32 字节");
        }
        return decoded;
    }

    private static byte[] contextBytes(String context) {
        return Objects.requireNonNull(context, "context 不能为空").getBytes(StandardCharsets.UTF_8);
    }
}
