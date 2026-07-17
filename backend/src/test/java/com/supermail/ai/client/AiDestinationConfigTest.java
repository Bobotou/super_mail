package com.supermail.ai.client;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class AiDestinationConfigTest {
    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(AiDestinationConfig.class)
            .withPropertyValues("spring.profiles.active=production");

    @Test
    void localDestinationOverrideCannotBeEnabledInOrdinaryProfiles() {
        contextRunner.withPropertyValues("app.ai.allow-local-destinations=true")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure())
                            .hasRootCauseMessage("本地 AI 目的地址仅允许在 local/test profile 启用");
                });
    }

    @Test
    void localDestinationOverrideIsExplicitAndDefaultsToFalse() {
        contextRunner.run(context -> assertThat(context).hasNotFailed());
        contextRunner.withPropertyValues(
                        "spring.profiles.active=local",
                        "app.ai.allow-local-destinations=true")
                .run(context -> assertThat(context).hasNotFailed());
    }
}
