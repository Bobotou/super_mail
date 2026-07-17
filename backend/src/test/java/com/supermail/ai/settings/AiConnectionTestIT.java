package com.supermail.ai.settings;

import com.supermail.ai.client.AiOperation;
import com.supermail.ai.client.AiServiceException;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.ai.client.OpenAiChatRequest.ChatMessage;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@Testcontainers
class AiConnectionTestIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private OpenAiCompatibleClient client;

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void testsUnsavedConfigurationWithCsrfAndDoesNotExposeItsApiKey() throws Exception {
        AuthenticatedUser user = register();
        when(client.complete(any(), eq(AiOperation.CONNECTION_TEST), any(), eq(0.0), eq(20))).thenReturn("连接成功");

        mockMvc.perform(post("/api/v1/ai/settings/test")
                        .cookie(user.session())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("sk-unsaved")))
                .andExpect(status().isForbidden());

        var response = mockMvc.perform(post("/api/v1/ai/settings/test")
                        .cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("sk-unsaved")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.model").value("deepseek-chat"))
                .andExpect(jsonPath("$.latencyMs").isNumber())
                .andReturn();

        assertThat(response.getResponse().getContentAsString()).doesNotContain("sk-unsaved");
        ArgumentCaptor<AiCredentials> credentials = ArgumentCaptor.forClass(AiCredentials.class);
        ArgumentCaptor<List<ChatMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(client).complete(credentials.capture(), eq(AiOperation.CONNECTION_TEST), messages.capture(), eq(0.0), eq(20));
        assertThat(credentials.getValue().baseUrl()).isEqualTo("https://api.deepseek.com");
        assertThat(credentials.getValue().apiKey()).isEqualTo("sk-unsaved");
        assertThat(messages.getValue()).containsExactly(
                new ChatMessage("system", "你是连接测试助手。"),
                new ChatMessage("user", "只回复：连接成功"));
    }

    @Test
    void reusesSavedKeyWhenTestingUpdatedConfigurationWithMaskedKey() throws Exception {
        AuthenticatedUser user = register();
        mockMvc.perform(put("/api/v1/ai/settings")
                        .cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("sk-saved-secret")))
                .andExpect(status().isOk());
        when(client.complete(any(), eq(AiOperation.CONNECTION_TEST), any(), eq(0.0), eq(20))).thenReturn("连接成功");

        var response = mockMvc.perform(post("/api/v1/ai/settings/test")
                        .cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("")))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.apiKey").doesNotExist())
                .andReturn();

        assertThat(response.getResponse().getContentAsString()).doesNotContain("sk-saved-secret");
        ArgumentCaptor<AiCredentials> credentials = ArgumentCaptor.forClass(AiCredentials.class);
        verify(client).complete(credentials.capture(), eq(AiOperation.CONNECTION_TEST), any(), eq(0.0), eq(20));
        assertThat(credentials.getValue().apiKey()).isEqualTo("sk-saved-secret");
    }

    @Test
    void mapsAiServiceFailuresToStableChineseApiErrors() throws Exception {
        AuthenticatedUser user = register();
        when(client.complete(any(), eq(AiOperation.CONNECTION_TEST), any(), eq(0.0), eq(20)))
                .thenThrow(new AiServiceException("AI_RATE_LIMITED", "模型服务请求过于频繁，请稍后重试", HttpStatus.TOO_MANY_REQUESTS));

        mockMvc.perform(post("/api/v1/ai/settings/test")
                        .cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("sk-unsaved")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.code").value("AI_RATE_LIMITED"))
                .andExpect(jsonPath("$.message").value("模型服务请求过于频繁，请稍后重试"));
    }

    @Test
    void doesNotReuseAnotherUsersSavedApiKey() throws Exception {
        AuthenticatedUser owner = register();
        mockMvc.perform(put("/api/v1/ai/settings")
                        .cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("sk-owner-secret")))
                .andExpect(status().isOk());
        AuthenticatedUser otherUser = register();

        mockMvc.perform(post("/api/v1/ai/settings/test")
                        .cookie(otherUser.session(), otherUser.csrfCookie())
                        .header("X-XSRF-TOKEN", otherUser.csrfToken())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestJson("")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"))
                .andExpect(jsonPath("$.message").value("请先保存并启用 AI 配置"));

        verifyNoInteractions(client);
    }

    private AuthenticatedUser register() throws Exception {
        String email = "ai-connection-" + UUID.randomUUID() + "@example.com";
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

    private static String requestJson(String apiKey) {
        return "{\"baseUrl\":\"https://api.deepseek.com/\",\"model\":\"deepseek-chat\",\"apiKey\":\"%s\",\"requestTimeoutSeconds\":60,\"enabled\":true}"
                .formatted(apiKey);
    }

    private record AuthenticatedUser(Cookie session, Cookie csrfCookie, String csrfToken) {
    }
}
