package com.supermail.ai.polish;

import com.supermail.ai.client.AiOperation;
import com.supermail.ai.client.HostResolver;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.ai.settings.AiCredentials;
import jakarta.servlet.http.Cookie;
import java.net.InetAddress;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@Testcontainers
class MailPolishControllerIT {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Autowired private MockMvc mockMvc;
    @MockitoBean private OpenAiCompatibleClient client;
    @MockitoBean private HostResolver hostResolver;

    @BeforeEach
    void resolveExampleAiHostToPublicAddress() throws Exception {
        when(hostResolver.resolve("api.example.com"))
                .thenReturn(new InetAddress[]{InetAddress.getByName("93.184.216.34")});
    }

    @DynamicPropertySource
    static void databaseProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
    }

    @Test
    void requiresAuthenticationAndCsrfThenUsesCurrentUsersCredentialsWithoutExposingSettings() throws Exception {
        var anonymousCsrf = mockMvc.perform(get("/api/v1/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        Cookie anonymousCsrfCookie = anonymousCsrf.getResponse().getCookie("XSRF-TOKEN");
        mockMvc.perform(post("/api/v1/ai/polish").cookie(anonymousCsrfCookie)
                        .header("X-XSRF-TOKEN", anonymousCsrf.getResponse().getContentAsString())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isUnauthorized());

        AuthenticatedUser user = register();
        mockMvc.perform(post("/api/v1/ai/polish").cookie(user.session())
                        .contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isForbidden());
        saveSettings(user, "sk-current-user-secret");
        when(client.complete(any(), eq(AiOperation.POLISH), any(), eq(0.2), eq(3000))).thenReturn("""
                {"bodyText":"Polished body","bodyHtml":"<p>Polished body</p>","changeNotes":["Tightened wording"]}
                """);

        var response = mockMvc.perform(post("/api/v1/ai/polish").cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken()).contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bodyText").value("Polished body"))
                .andExpect(jsonPath("$.bodyHtml").value("<p>Polished body</p>"))
                .andExpect(jsonPath("$.changeNotes[0]").value("Tightened wording"))
                .andExpect(jsonPath("$.baseUrl").doesNotExist())
                .andExpect(jsonPath("$.model").doesNotExist())
                .andExpect(jsonPath("$.apiKey").doesNotExist())
                .andReturn();

        assertThat(response.getResponse().getContentAsString()).doesNotContain("sk-current-user-secret");
        ArgumentCaptor<AiCredentials> credentials = ArgumentCaptor.forClass(AiCredentials.class);
        verify(client).complete(credentials.capture(), eq(AiOperation.POLISH), any(), eq(0.2), eq(3000));
        assertThat(credentials.getValue().apiKey()).isEqualTo("sk-current-user-secret");
    }

    @Test
    void rejectsInvalidBodyBeforeCallingTheModel() throws Exception {
        AuthenticatedUser user = register();

        mockMvc.perform(post("/api/v1/ai/polish").cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"subject\":\"Subject\",\"bodyText\":\"  \",\"bodyHtml\":\"<p>Body</p>\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));

        verifyNoInteractions(client);
    }

    @Test
    void doesNotUseAnotherUsersAiSettings() throws Exception {
        AuthenticatedUser owner = register();
        saveSettings(owner, "sk-owner-secret");
        AuthenticatedUser otherUser = register();

        mockMvc.perform(post("/api/v1/ai/polish").cookie(otherUser.session(), otherUser.csrfCookie())
                        .header("X-XSRF-TOKEN", otherUser.csrfToken()).contentType(MediaType.APPLICATION_JSON).content(validRequest()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("AI_NOT_CONFIGURED"));

        verifyNoInteractions(client);
    }

    private AuthenticatedUser register() throws Exception {
        String email = "ai-polish-" + UUID.randomUUID() + "@example.com";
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

    private void saveSettings(AuthenticatedUser user, String apiKey) throws Exception {
        mockMvc.perform(put("/api/v1/ai/settings").cookie(user.session(), user.csrfCookie())
                        .header("X-XSRF-TOKEN", user.csrfToken()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"baseUrl\":\"https://api.example.com\",\"model\":\"test-model\",\"apiKey\":\"%s\",\"requestTimeoutSeconds\":60,\"enabled\":true}".formatted(apiKey)))
                .andExpect(status().isOk());
    }

    private static String validRequest() {
        return "{\"subject\":\"Subject\",\"bodyText\":\"Original body\",\"bodyHtml\":\"<p>Original body</p>\"}";
    }

    private record AuthenticatedUser(Cookie session, Cookie csrfCookie, String csrfToken) {
    }
}
