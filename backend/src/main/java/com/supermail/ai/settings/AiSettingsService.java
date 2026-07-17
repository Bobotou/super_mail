package com.supermail.ai.settings;

import com.supermail.ai.client.AiOperation;
import com.supermail.ai.client.AiDestinationValidator;
import com.supermail.ai.client.AiServiceException;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.ai.client.OpenAiChatRequest.ChatMessage;
import com.supermail.ai.settings.dto.AiConnectionTestResponse;
import com.supermail.ai.settings.dto.AiSettingsRequest;
import com.supermail.ai.settings.dto.AiSettingsResponse;
import com.supermail.common.crypto.EnvelopeEncryptor;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class AiSettingsService {
    private final AiSettingsRepository repository;
    private final EnvelopeEncryptor encryptor;
    private final OpenAiCompatibleClient client;
    private final AiDestinationValidator destinationValidator;
    private final EncryptedValueCodec encryptedValueCodec = new EncryptedValueCodec();

    @Autowired
    public AiSettingsService(AiSettingsRepository repository, EnvelopeEncryptor encryptor, OpenAiCompatibleClient client,
            AiDestinationValidator destinationValidator) {
        this.repository = repository;
        this.encryptor = encryptor;
        this.client = client;
        this.destinationValidator = destinationValidator;
    }

    public AiSettingsResponse get(UUID userId) {
        return repository.findByUserId(userId)
                .map(settings -> response(userId, settings))
                .orElseGet(() -> new AiSettingsResponse(false, null, null, null, null, null, null));
    }

    public AiSettingsResponse save(UUID userId, AiSettingsRequest request) {
        AiSettings existing = repository.findByUserId(userId).orElse(null);
        String encryptedApiKey = encryptedApiKey(userId, request.apiKey(), existing);
        AiSettings saved = repository.upsert(new AiSettings(
                UUID.randomUUID(), userId, validateBaseUrl(request.baseUrl()), normalizeModel(request.model()),
                encryptedApiKey, validateTimeout(request.requestTimeoutSeconds()), request.enabled(), Instant.now(), Instant.now()));
        return response(userId, saved);
    }

    public AiCredentials credentials(UUID userId) {
        AiSettings settings = repository.findByUserId(userId)
                .filter(AiSettings::enabled)
                .orElseThrow(AiSettingsService::notConfigured);
        return new AiCredentials(settings.baseUrl(), settings.model(), decryptApiKey(userId, settings.encryptedApiKey()),
                Duration.ofSeconds(settings.requestTimeoutSeconds()));
    }

    public AiConnectionTestResponse test(UUID userId, AiSettingsRequest request) {
        AiCredentials credentials = testCredentials(userId, request);
        long startedAt = System.nanoTime();
        client.complete(credentials, AiOperation.CONNECTION_TEST, List.of(
                new ChatMessage("system", "你是连接测试助手。"),
                new ChatMessage("user", "只回复：连接成功")), 0.0, 20);
        long latencyMs = Duration.ofNanos(System.nanoTime() - startedAt).toMillis();
        return new AiConnectionTestResponse(true, credentials.model(), latencyMs);
    }

    private AiSettingsResponse response(UUID userId, AiSettings settings) {
        return new AiSettingsResponse(true, settings.baseUrl(), settings.model(),
                mask(decryptApiKey(userId, settings.encryptedApiKey())), settings.requestTimeoutSeconds(),
                settings.enabled(), settings.updatedAt());
    }

    private AiCredentials testCredentials(UUID userId, AiSettingsRequest request) {
        String apiKey = request.apiKey();
        if (apiKey == null || apiKey.isBlank()) {
            AiSettings saved = repository.findByUserId(userId).orElseThrow(AiSettingsService::notConfigured);
            apiKey = decryptApiKey(userId, saved.encryptedApiKey());
        } else {
            apiKey = normalizeApiKey(apiKey);
        }
        return new AiCredentials(validateBaseUrl(request.baseUrl()), normalizeModel(request.model()), apiKey,
                Duration.ofSeconds(validateTimeout(request.requestTimeoutSeconds())));
    }

    private String encryptedApiKey(UUID userId, String apiKey, AiSettings existing) {
        if (apiKey == null || apiKey.isBlank()) {
            if (existing == null) {
                throw new IllegalArgumentException("首次保存 AI 配置时必须提供 API Key");
            }
            return existing.encryptedApiKey();
        }
        return encryptedValueCodec.encode(encryptor.encrypt(
                normalizeApiKey(apiKey).getBytes(StandardCharsets.UTF_8), context(userId)));
    }

    private String decryptApiKey(UUID userId, String encryptedApiKey) {
        return new String(encryptor.decrypt(encryptedValueCodec.decode(encryptedApiKey), context(userId)), StandardCharsets.UTF_8);
    }

    private String validateBaseUrl(String baseUrl) {
        return destinationValidator.validate(baseUrl).baseUri().toString();
    }

    private static String normalizeModel(String model) {
        return requireText(model, "AI 模型名称不能为空");
    }

    private static String requireText(String value, String message) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException(message);
        }
        return value.strip();
    }

    private static int validateTimeout(int timeoutSeconds) {
        if (timeoutSeconds < 10 || timeoutSeconds > 180) {
            throw new IllegalArgumentException("AI 请求超时必须在 10 到 180 秒之间");
        }
        return timeoutSeconds;
    }

    private static String normalizeApiKey(String apiKey) {
        if (apiKey.chars().anyMatch(Character::isISOControl)) {
            throw new IllegalArgumentException("API Key 不能包含控制字符");
        }
        return apiKey.strip();
    }

    private static String mask(String apiKey) {
        if (apiKey.length() <= 4) {
            return "****";
        }
        int prefixLength = Math.min(3, apiKey.length() - 4);
        return apiKey.substring(0, prefixLength) + "****" + apiKey.substring(apiKey.length() - 4);
    }

    private static String context(UUID userId) {
        return "ai-settings:" + userId;
    }

    private static AiServiceException notConfigured() {
        return new AiServiceException("AI_NOT_CONFIGURED", "请先保存并启用 AI 配置", org.springframework.http.HttpStatus.BAD_REQUEST);
    }
}
