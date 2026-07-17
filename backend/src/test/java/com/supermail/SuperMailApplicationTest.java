package com.supermail;

import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootVersion;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class SuperMailApplicationTest {
    @Test
    void contextLoads() {}

    @Test
    void usesTheSupportedSpringBootVersion() {
        assertThat(SpringBootVersion.getVersion()).startsWith("3.5.");
    }
}
