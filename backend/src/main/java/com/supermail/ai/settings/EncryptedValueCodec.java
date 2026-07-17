package com.supermail.ai.settings;

import com.supermail.common.crypto.EncryptedValue;
import java.util.Base64;

final class EncryptedValueCodec {
    private static final String DELIMITER = ".";

    String encode(EncryptedValue value) {
        return value.keyVersion() + DELIMITER
                + Base64.getUrlEncoder().withoutPadding().encodeToString(value.iv()) + DELIMITER
                + Base64.getUrlEncoder().withoutPadding().encodeToString(value.ciphertext());
    }

    EncryptedValue decode(String stored) {
        String[] parts = stored.split("\\.", -1);
        if (parts.length != 3 || parts[0].isBlank()) {
            throw new IllegalArgumentException("已保存的 AI 密钥格式无效");
        }
        return new EncryptedValue(parts[0], Base64.getUrlDecoder().decode(parts[1]), Base64.getUrlDecoder().decode(parts[2]));
    }
}
