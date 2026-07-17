package com.supermail.ai.client;

import java.net.InetAddress;
import java.util.Arrays;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration(proxyBeanMethods = false)
class AiDestinationConfig {
    private static final Set<String> LOCAL_PROFILES = Set.of("local", "test");

    @Bean
    HostResolver hostResolver() {
        return InetAddress::getAllByName;
    }

    @Bean
    AiDestinationValidator aiDestinationValidator(
            HostResolver hostResolver,
            Environment environment,
            @Value("${app.ai.allow-local-destinations:false}") boolean allowLocalDestinations) {
        boolean localProfile = Arrays.stream(environment.getActiveProfiles()).anyMatch(LOCAL_PROFILES::contains);
        if (allowLocalDestinations && !localProfile) {
            throw new IllegalStateException("本地 AI 目的地址仅允许在 local/test profile 启用");
        }
        return new AiDestinationValidator(hostResolver, allowLocalDestinations);
    }
}
