package com.supermail.ai.settings;

import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@Testcontainers
class AiSettingsRepositoryIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private AuthRepository users;
    @Autowired private AiSettingsRepository settings;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void upsertUpdatesTheOwnersSingleRowAndNeverReturnsAnotherUsersSettings() {
        User owner = users.insert(User.newUser("ai-owner@example.com", "hash"));
        User stranger = users.insert(User.newUser("ai-stranger@example.com", "hash"));
        AiSettings initial = settings(owner.id(), "https://api.example.com", "model-one", "ciphertext-one", 60, true);

        AiSettings created = settings.upsert(initial);
        AiSettings updated = settings.upsert(new AiSettings(UUID.randomUUID(), owner.id(),
                "https://api.example.com/v2", "model-two", "ciphertext-two", 90, false, null, null));

        assertThat(created.id()).isEqualTo(initial.id());
        assertThat(created.createdAt()).isNotNull();
        assertThat(created.updatedAt()).isNotNull();
        assertThat(updated.id()).isEqualTo(initial.id());
        assertThat(updated.createdAt()).isEqualTo(created.createdAt());
        assertThat(updated.baseUrl()).isEqualTo("https://api.example.com/v2");
        assertThat(updated.model()).isEqualTo("model-two");
        assertThat(updated.encryptedApiKey()).isEqualTo("ciphertext-two");
        assertThat(updated.requestTimeoutSeconds()).isEqualTo(90);
        assertThat(updated.enabled()).isFalse();
        assertThat(settings.findByUserId(owner.id())).contains(updated);
        assertThat(settings.findByUserId(stranger.id())).isEmpty();
    }

    private static AiSettings settings(UUID userId, String baseUrl, String model, String encryptedApiKey,
            int timeoutSeconds, boolean enabled) {
        return new AiSettings(UUID.randomUUID(), userId, baseUrl, model, encryptedApiKey,
                timeoutSeconds, enabled, Instant.now(), Instant.now());
    }
}
