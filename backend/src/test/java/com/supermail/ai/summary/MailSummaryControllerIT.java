package com.supermail.ai.summary;

import com.supermail.account.MailAccount;
import com.supermail.account.MailAccountRepository;
import com.supermail.account.ProviderType;
import com.supermail.ai.client.AiOperation;
import com.supermail.ai.client.AiServiceException;
import com.supermail.ai.client.HostResolver;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.auth.AuthRepository;
import com.supermail.auth.User;
import com.supermail.message.MailMessage;
import com.supermail.message.MailMessageRepository;
import jakarta.servlet.http.Cookie;
import java.net.InetAddress;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@Testcontainers
class MailSummaryControllerIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private MockMvc mockMvc;
    @Autowired private AuthRepository users;
    @Autowired private MailAccountRepository accounts;
    @Autowired private MailMessageRepository messages;
    @Autowired private MailAiSummaryRepository summaries;
    @MockitoBean private OpenAiCompatibleClient client;
    @MockitoBean private HostResolver hostResolver;

    @BeforeEach
    void resolveExampleAiHostToPublicAddress() throws Exception {
        when(hostResolver.resolve("example.com"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void getsEmptyCacheThenGeneratesCachesAndRegeneratesSummary() throws Exception {
        AuthenticatedUser owner = register();
        saveSettings(owner);
        MailMessage message = messageFor(owner.user());

        mockMvc.perform(get(summaryPath(message)).cookie(owner.session()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated").value(false))
                .andExpect(jsonPath("$.keyPoints").isArray())
                .andExpect(jsonPath("$.keyPoints").isEmpty())
                .andExpect(jsonPath("$.model").value(org.hamcrest.Matchers.nullValue()));
        verify(client, never()).complete(any(), any(), any(), any(Double.class), any(Integer.class));

        when(client.complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200))).thenReturn(summaryJson("first"));
        mockMvc.perform(post(summaryPath(message)).cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.generated").value(true))
                .andExpect(jsonPath("$.overview").value("first"));
        verify(client).complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200));

        mockMvc.perform(post(summaryPath(message)).cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview").value("first"));
        verify(client).complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200));

        when(client.complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200))).thenReturn(summaryJson("second"));
        mockMvc.perform(post(summaryPath(message) + "/regenerate").cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview").value("second"));
        verify(client, org.mockito.Mockito.times(2)).complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200));
        summaries.find(owner.user().id(), message.id()).ifPresent(summary ->
                org.assertj.core.api.Assertions.assertThat(summary.summary().overview()).isEqualTo("second"));
    }

    @Test
    void returnsStableNotConfiguredCodeWhenGeneratingWithoutAiSettings() throws Exception {
        AuthenticatedUser owner = register();
        MailMessage message = messageFor(owner.user());

        mockMvc.perform(post(summaryPath(message)).cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"));
        verify(client, never()).complete(any(), any(), any(), any(Double.class), any(Integer.class));
    }

    @Test
    void rejectsMissingAndIncorrectCsrfForBothSummaryWriteEndpoints() throws Exception {
        AuthenticatedUser owner = register();
        MailMessage message = messageFor(owner.user());

        for (String path : java.util.List.of(summaryPath(message), summaryPath(message) + "/regenerate")) {
            mockMvc.perform(post(path).cookie(owner.session(), owner.csrfCookie()))
                    .andExpect(status().isForbidden());
            mockMvc.perform(post(path).cookie(owner.session(), owner.csrfCookie())
                            .header("X-XSRF-TOKEN", "incorrect-token"))
                    .andExpect(status().isForbidden());
        }
        verify(client, never()).complete(any(), any(), any(), any(Double.class), any(Integer.class));
    }

    @Test
    void leavesCachedSummaryUntouchedWhenRegenerationFailsAndHidesOtherUsersMessages() throws Exception {
        AuthenticatedUser owner = register();
        AuthenticatedUser stranger = register();
        saveSettings(owner);
        MailMessage message = messageFor(owner.user());
        summaries.upsert(new MailAiSummary(UUID.randomUUID(), owner.user().id(), message.id(),
                new MailAiSummary.Content("cached", java.util.List.of(), java.util.List.of(), java.util.List.of(), java.util.List.of()),
                "cached-model", false, Instant.now()));
        when(client.complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200)))
                .thenThrow(new AiServiceException("AI_TIMEOUT", "timeout", HttpStatus.GATEWAY_TIMEOUT));

        mockMvc.perform(post(summaryPath(message) + "/regenerate").cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isGatewayTimeout())
                .andExpect(jsonPath("$.code").value("AI_TIMEOUT"));
        org.assertj.core.api.Assertions.assertThat(summaries.find(owner.user().id(), message.id()))
                .get().extracting(summary -> summary.summary().overview()).isEqualTo("cached");

        mockMvc.perform(get(summaryPath(message)).cookie(stranger.session()))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(summaryPath(message)).cookie(stranger.session(), stranger.csrfCookie())
                        .header("X-XSRF-TOKEN", stranger.csrfToken()))
                .andExpect(status().isNotFound());
        verify(client).complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200));
    }

    @Test
    void returnsStableUpstreamFailureCodeWhenRegenerationFails() throws Exception {
        AuthenticatedUser owner = register();
        saveSettings(owner);
        MailMessage message = messageFor(owner.user());
        when(client.complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200)))
                .thenThrow(new AiServiceException(
                        "AI_SERVICE_UNAVAILABLE", "模型服务暂时不可用，请稍后重试", HttpStatus.BAD_GATEWAY));

        mockMvc.perform(post(summaryPath(message) + "/regenerate").cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isBadGateway())
                .andExpect(jsonPath("$.code").value("AI_SERVICE_UNAVAILABLE"));
    }

    @Test
    void derivesPlainTextFromHtmlWhenBodyTextIsBlank() throws Exception {
        AuthenticatedUser owner = register();
        saveSettings(owner);
        MailMessage message = messageFor(owner.user(), "  ", "<div>HTML-only <strong>正文</strong><script>ignore()</script></div>");
        when(client.complete(any(), eq(AiOperation.SUMMARY), any(), eq(0.1), eq(2200))).thenReturn(summaryJson("html"));

        mockMvc.perform(post(summaryPath(message)).cookie(owner.session(), owner.csrfCookie())
                        .header("X-XSRF-TOKEN", owner.csrfToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.overview").value("html"));

        ArgumentCaptor<java.util.List<com.supermail.ai.client.OpenAiChatRequest.ChatMessage>> prompts =
                ArgumentCaptor.forClass(java.util.List.class);
        verify(client).complete(any(), eq(AiOperation.SUMMARY), prompts.capture(), eq(0.1), eq(2200));
        String userPrompt = prompts.getValue().get(1).content();
        org.assertj.core.api.Assertions.assertThat(userPrompt)
                .contains("HTML-only 正文")
                .doesNotContain("<strong>", "<script>", "ignore()");
    }

    private MailMessage messageFor(User user) {
        return messageFor(user, "Body", "<p>Body</p>");
    }

    private MailMessage messageFor(User user, String bodyText, String bodyHtml) {
        MailAccount account = accounts.insert(MailAccount.newAccount(user.id(), ProviderType.IMAP_SMTP,
                "mail-" + UUID.randomUUID() + "@example.com", "ciphertext"));
        MailMessage message = MailMessage.inbox(account.id(), 1L, "sender@example.com", "recipient@example.com",
                "Subject", bodyText, bodyHtml, Instant.now(), false);
        messages.upsertInbox(message);
        return message;
    }

    private AuthenticatedUser register() throws Exception {
        String email = "summary-" + UUID.randomUUID() + "@example.com";
        var registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated()).andReturn();
        Cookie session = registered.getResponse().getCookie("SUPERMAIL_SESSION");
        var csrf = mockMvc.perform(get("/api/v1/auth/csrf").cookie(session)).andExpect(status().isOk()).andReturn();
        User user = users.findByEmail(email).orElseThrow();
        return new AuthenticatedUser(user, session, csrf.getResponse().getCookie("XSRF-TOKEN"), csrf.getResponse().getContentAsString());
    }

    private void saveSettings(AuthenticatedUser user) throws Exception {
        mockMvc.perform(put("/api/v1/ai/settings").cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken())
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"baseUrl\":\"https://example.com\",\"model\":\"test-model\",\"apiKey\":\"sk-secret\",\"requestTimeoutSeconds\":60,\"enabled\":true}"))
                .andExpect(status().isOk());
    }

    private static String summaryPath(MailMessage message) {
        return "/api/v1/messages/" + message.id() + "/ai-summary";
    }

    private static String summaryJson(String overview) {
        return "{\"overview\":\"%s\",\"keyPoints\":[\"key\"],\"actionItems\":[],\"importantFacts\":[],\"risks\":[]}".formatted(overview);
    }

    private record AuthenticatedUser(User user, Cookie session, Cookie csrfCookie, String csrfToken) {
    }
}
