package com.supermail.config;

import com.supermail.common.crypto.AesGcmEnvelopeEncryptor;
import com.supermail.common.crypto.EnvelopeEncryptor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.Set;

@Configuration
public class CryptoConfig {
    static final String KNOWN_DEVELOPMENT_KEY =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final byte[] KNOWN_DEVELOPMENT_KEY_BYTES =
            Base64.getDecoder().decode(KNOWN_DEVELOPMENT_KEY);
    private static final String INVALID_BASE64_MESSAGE =
            "APP_ENCRYPTION_KEY 必须是带正确 padding 且不含空白的规范 Base64";
    private static final Set<String> DEVELOPMENT_PROFILES = Set.of("local", "test");

    @Bean
    EnvelopeEncryptor envelopeEncryptor(
            @Value("${app.encryption-key:}") String encryptionKey,
            @Value("${app.encryption-key-version:v1}") String keyVersion,
            Environment environment) {
        if (encryptionKey == null || encryptionKey.isEmpty()) {
            throw new IllegalStateException("APP_ENCRYPTION_KEY 必须配置");
        }
        byte[] keyBytes = decodeCanonicalKey(encryptionKey);
        boolean developmentProfile = Arrays.stream(environment.getActiveProfiles())
                .anyMatch(DEVELOPMENT_PROFILES::contains);
        if (MessageDigest.isEqual(KNOWN_DEVELOPMENT_KEY_BYTES, keyBytes) && !developmentProfile) {
            throw new IllegalStateException("仓库已知开发密钥仅允许在 local/test profile 使用");
        }
        return new AesGcmEnvelopeEncryptor(encryptionKey, keyVersion);
    }

    private static byte[] decodeCanonicalKey(String encryptionKey) {
        final byte[] decoded;
        try {
            decoded = Base64.getDecoder().decode(encryptionKey);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(INVALID_BASE64_MESSAGE);
        }
        if (!Base64.getEncoder().encodeToString(decoded).equals(encryptionKey)) {
            throw new IllegalStateException(INVALID_BASE64_MESSAGE);
        }
        if (decoded.length != 32) {
            throw new IllegalArgumentException("AES-256 密钥必须是 32 字节");
        }
        return decoded;
    }
}
