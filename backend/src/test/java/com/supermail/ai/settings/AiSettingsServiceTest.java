package com.supermail.ai.settings;

import com.supermail.ai.settings.dto.AiSettingsRequest;
import com.supermail.ai.client.AiDestinationValidator;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.common.crypto.AesGcmEnvelopeEncryptor;
import com.supermail.common.crypto.EnvelopeEncryptor;
import com.supermail.common.crypto.SecretDecryptionException;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

class AiSettingsServiceTest {
    private final EnvelopeEncryptor encryptor = new AesGcmEnvelopeEncryptor(
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=", "v1");

    @Test
    void encryptsMasksAndDecryptsTheUsersApiKey() {
        InMemoryAiSettingsRepository repository = new InMemoryAiSettingsRepository();
        AiSettingsService service = service(repository);
        UUID userId = UUID.randomUUID();

        service.save(userId, request("https://api.deepseek.com", "deepseek-chat", "sk-secret", 60, true));

        assertThat(repository.saved().encryptedApiKey()).doesNotContain("sk-secret");
        assertThat(service.get(userId).maskedApiKey()).isEqualTo("sk-****cret");
        assertThat(service.credentials(userId).apiKey()).isEqualTo("sk-secret");
    }

    @Test
    void retainsTheExistingApiKeyWhenAnUpdateOmitsIt() {
        InMemoryAiSettingsRepository repository = new InMemoryAiSettingsRepository();
        AiSettingsService service = service(repository);
        UUID userId = UUID.randomUUID();
        service.save(userId, request("https://api.deepseek.com", "deepseek-chat", "sk-secret", 60, true));

        service.save(userId, request("https://api.deepseek.com/", "deepseek-reasoner", null, 90, true));

        assertThat(service.credentials(userId).apiKey()).isEqualTo("sk-secret");
        assertThat(service.get(userId).baseUrl()).isEqualTo("https://api.deepseek.com");
        assertThat(service.get(userId).model()).isEqualTo("deepseek-reasoner");
        assertThat(service.get(userId).requestTimeoutSeconds()).isEqualTo(90);
        assertThat(service.get(userId).enabled()).isTrue();
    }

    @Test
    void bindsEncryptedApiKeysToTheirUserId() {
        InMemoryAiSettingsRepository repository = new InMemoryAiSettingsRepository();
        AiSettingsService service = service(repository);
        UUID ownerId = UUID.randomUUID();
        UUID otherUserId = UUID.randomUUID();
        service.save(ownerId, request("https://api.deepseek.com", "deepseek-chat", "sk-secret", 60, true));
        repository.returnSavedForEveryUser = true;

        assertThatThrownBy(() -> service.credentials(otherUserId))
                .isInstanceOf(SecretDecryptionException.class);
    }

    @Test
    void rejectsPrivateAndMixedDnsDestinationsBeforeSaving() {
        InMemoryAiSettingsRepository repository = new InMemoryAiSettingsRepository();
        AiSettingsService privateService = service(repository,
                new InetAddress[]{address("10.0.0.4")});
        AiSettingsService mixedService = service(repository,
                new InetAddress[]{address("93.184.216.34"), address("192.168.1.4")});

        assertThatThrownBy(() -> privateService.save(UUID.randomUUID(),
                request("https://model.example.com", "model", "sk-secret", 60, true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> mixedService.save(UUID.randomUUID(),
                request("https://model.example.com", "model", "sk-secret", 60, true)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(repository.saved()).isNull();
    }

    @Test
    void rejectsPrivateDestinationBeforeConnectionTestCallsClient() {
        InMemoryAiSettingsRepository repository = new InMemoryAiSettingsRepository();
        OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
        AiSettingsService service = new AiSettingsService(repository, encryptor, client,
                new AiDestinationValidator(host -> new InetAddress[]{address("127.0.0.1")}, false));

        assertThatThrownBy(() -> service.test(UUID.randomUUID(),
                request("http://localhost", "model", "sk-secret", 60, true)))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(client);
    }

    private AiSettingsService service(InMemoryAiSettingsRepository repository) {
        return service(repository, new InetAddress[]{address("93.184.216.34")});
    }

    private AiSettingsService service(InMemoryAiSettingsRepository repository, InetAddress[] addresses) {
        return new AiSettingsService(repository, encryptor, null,
                new AiDestinationValidator(host -> addresses, false));
    }

    private static InetAddress address(String value) {
        try {
            return InetAddress.getByName(value);
        } catch (UnknownHostException exception) {
            throw new AssertionError(exception);
        }
    }

    private static AiSettingsRequest request(String baseUrl, String model, String apiKey, int timeoutSeconds, boolean enabled) {
        return new AiSettingsRequest(baseUrl, model, apiKey, timeoutSeconds, enabled);
    }

    private static final class InMemoryAiSettingsRepository extends AiSettingsRepository {
        private AiSettings saved;
        private boolean returnSavedForEveryUser;

        private InMemoryAiSettingsRepository() {
            super(null);
        }

        @Override
        public Optional<AiSettings> findByUserId(UUID userId) {
            if (saved == null || (!returnSavedForEveryUser && !saved.userId().equals(userId))) {
                return Optional.empty();
            }
            return Optional.of(saved);
        }

        @Override
        public AiSettings upsert(AiSettings settings) {
            if (saved != null && saved.userId().equals(settings.userId())) {
                saved = new AiSettings(saved.id(), settings.userId(), settings.baseUrl(), settings.model(),
                        settings.encryptedApiKey(), settings.requestTimeoutSeconds(), settings.enabled(),
                        saved.createdAt(), settings.updatedAt());
            } else {
                saved = settings;
            }
            return saved;
        }

        private AiSettings saved() {
            return saved;
        }
    }
}
