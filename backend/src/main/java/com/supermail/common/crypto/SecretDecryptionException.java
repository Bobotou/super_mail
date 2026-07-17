package com.supermail.common.crypto;

public final class SecretDecryptionException extends RuntimeException {
    public SecretDecryptionException(Throwable cause) {
        super("无法解密密钥", cause);
    }
}
