package com.supermail.config;

import com.supermail.common.crypto.EnvelopeEncryptor;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.MapPropertySource;

import java.util.Base64;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityStartupConfigTest {
    private static final String KNOWN_DEVELOPMENT_KEY =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";
    private static final String MANAGED_KEY =
            "c3VwZXItbWFpbC1tYW5hZ2VkLWtleS0zMi1ieXRlcyE=";
    private static final String NON_CANONICAL_EQUIVALENT_DEVELOPMENT_KEY =
            "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWZ=";
    private static final String INVALID_BASE64_MESSAGE =
            "APP_ENCRYPTION_KEY 必须是带正确 padding 且不含空白的规范 Base64";

    private final ApplicationContextRunner cryptoContext = new ApplicationContextRunner()
            .withUserConfiguration(CryptoConfig.class)
            .withPropertyValues("spring.profiles.active=production");

    @Test
    void ordinaryStartupFailsWhenEncryptionKeyIsMissing() {
        cryptoContext.run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage("APP_ENCRYPTION_KEY 必须配置");
        });
    }

    @Test
    void ordinaryStartupRejectsRepositoryKnownDevelopmentKey() {
        cryptoContext.withPropertyValues("app.encryption-key=" + KNOWN_DEVELOPMENT_KEY)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("仓库已知开发密钥仅允许在 local/test profile 使用");
                });
    }

    @Test
    void ordinaryStartupRejectsNonCanonicalEncodingOfDevelopmentKeyBytes() {
        assertThat(Base64.getDecoder().decode(NON_CANONICAL_EQUIVALENT_DEVELOPMENT_KEY))
                .containsExactly(Base64.getDecoder().decode(KNOWN_DEVELOPMENT_KEY));
        assertRejectedAsNonCanonical(NON_CANONICAL_EQUIVALENT_DEVELOPMENT_KEY);
    }

    @Test
    void ordinaryStartupRejectsUnpaddedBase64() {
        assertRejectedAsNonCanonical(KNOWN_DEVELOPMENT_KEY.substring(0, KNOWN_DEVELOPMENT_KEY.length() - 1));
    }

    @Test
    void ordinaryStartupRejectsBase64ContainingWhitespace() {
        for (String key : new String[]{
                " " + KNOWN_DEVELOPMENT_KEY,
                KNOWN_DEVELOPMENT_KEY + " ",
                KNOWN_DEVELOPMENT_KEY.substring(0, 12) + "\t" + KNOWN_DEVELOPMENT_KEY.substring(12)}) {
            assertRejectedAsNonCanonical(key);
        }
    }

    @Test
    void ordinaryStartupRejectsInvalidBase64() {
        assertRejectedAsNonCanonical(MANAGED_KEY.substring(0, MANAGED_KEY.length() - 1) + "#");
    }

    @Test
    void ordinaryStartupAcceptsAnExplicitManagedKey() {
        cryptoContext.withPropertyValues("app.encryption-key=" + MANAGED_KEY)
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(EnvelopeEncryptor.class);
                });
    }

    @Test
    void localAndTestProfilesMayUseTheKnownDevelopmentKey() {
        for (String profile : new String[]{"local", "test"}) {
            cryptoContext.withPropertyValues(
                            "spring.profiles.active=" + profile,
                            "app.encryption-key=" + KNOWN_DEVELOPMENT_KEY)
                    .run(context -> {
                        assertThat(context).hasNotFailed();
                        assertThat(context).hasSingleBean(EnvelopeEncryptor.class);
                    });
        }
    }

    @Test
    void localAndTestProfilesStillRejectNonCanonicalDevelopmentKeyRepresentations() {
        for (String profile : new String[]{"local", "test"}) {
            for (String key : new String[]{
                    NON_CANONICAL_EQUIVALENT_DEVELOPMENT_KEY,
                    KNOWN_DEVELOPMENT_KEY.substring(0, KNOWN_DEVELOPMENT_KEY.length() - 1),
                    " " + KNOWN_DEVELOPMENT_KEY}) {
                withRawEncryptionKey(cryptoContext.withPropertyValues(
                                "spring.profiles.active=" + profile), key)
                        .run(context -> {
                            assertThat(context).hasFailed();
                            assertThat(context.getStartupFailure()).hasRootCauseMessage(INVALID_BASE64_MESSAGE);
                        });
            }
        }
    }

    private void assertRejectedAsNonCanonical(String key) {
        withRawEncryptionKey(cryptoContext, key)
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).hasRootCauseMessage(INVALID_BASE64_MESSAGE);
                });
    }

    private ApplicationContextRunner withRawEncryptionKey(ApplicationContextRunner runner, String key) {
        return runner.withInitializer(context -> context.getEnvironment().getPropertySources().addFirst(
                new MapPropertySource("raw-encryption-key", Map.of("app.encryption-key", key))));
    }

}
