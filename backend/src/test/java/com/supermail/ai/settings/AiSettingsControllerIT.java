package com.supermail.ai.settings;

import jakarta.servlet.http.Cookie;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@Testcontainers
class AiSettingsControllerIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private MockMvc mockMvc;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void protectsAndIsolatesAiSettingsWhileKeepingApiKeysMasked() throws Exception {
        mockMvc.perform(get("/api/v1/ai/settings"))
                .andExpect(status().isUnauthorized());

        AuthenticatedUser userA = register();
        mockMvc.perform(get("/api/v1/ai/settings").cookie(userA.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false));

        mockMvc.perform(put("/api/v1/ai/settings")
                        .cookie(userA.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/v1/ai/settings")
                        .cookie(userA.session(), userA.csrfCookie())
                        .header("X-XSRF-TOKEN", userA.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(true))
                .andExpect(jsonPath("$.baseUrl").value("https://api.deepseek.com"))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andExpect(jsonPath("$.maskedApiKey").value("sk-****cret"))
                .andExpect(jsonPath("$.apiKey").doesNotExist());

        AuthenticatedUser userB = register();
        mockMvc.perform(get("/api/v1/ai/settings").cookie(userB.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.configured").value(false))
                .andExpect(jsonPath("$.baseUrl").doesNotExist())
                .andExpect(jsonPath("$.maskedApiKey").doesNotExist());
    }

    @Test
    void mapsInvalidServiceUrlToStableValidationError() throws Exception {
        AuthenticatedUser user = register();

        assertValidationError(user, requestJson("ftp://invalid.example.com", "sk-secret", 60));
    }

    @Test
    void mapsInvalidTimeoutToStableValidationError() throws Exception {
        AuthenticatedUser user = register();

        assertValidationError(user, requestJson("https://api.deepseek.com", "sk-secret", 5));
    }

    @Test
    void rejectsControlCharactersInApiKeyWithStableValidationError() throws Exception {
        AuthenticatedUser user = register();

        assertValidationError(user,
                requestJson("https://api.deepseek.com", "sensitive-token\\r\\ninjected-header", 60));
    }

    private void assertValidationError(AuthenticatedUser user, String request) throws Exception {
        mockMvc.perform(put("/api/v1/ai/settings")
                        .cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value("请求参数校验失败。"));
    }

    private AuthenticatedUser register() throws Exception {
        String email = "ai-settings-" + UUID.randomUUID() + "@example.com";
        var registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie session = registered.getResponse().getCookie("SUPERMAIL_SESSION");
        var csrf = mockMvc.perform(get("/api/v1/auth/csrf").cookie(session))
                .andExpect(status().isOk())
                .andReturn();
        return new AuthenticatedUser(session, csrf.getResponse().getCookie("XSRF-TOKEN"), csrf.getResponse().getContentAsString());
    }

    private static String requestJson() {
        return requestJson("https://api.deepseek.com/", "sk-secret", 60);
    }

    private static String requestJson(String baseUrl, String apiKey, int timeoutSeconds) {
        return "{\"baseUrl\":\"%s\",\"model\":\"deepseek-chat\",\"apiKey\":\"%s\",\"requestTimeoutSeconds\":%d,\"enabled\":true}"
                .formatted(baseUrl, apiKey, timeoutSeconds);
    }

    private record AuthenticatedUser(Cookie session, Cookie csrfCookie, String csrfToken) {
    }
}
