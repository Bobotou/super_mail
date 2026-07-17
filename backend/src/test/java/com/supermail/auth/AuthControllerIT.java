package com.supermail.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
@Import(AuthControllerIT.ProtectedProbeController.class)
class AuthControllerIT {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void registerCreatesHttpOnlySession() throws Exception {
        String email = "alice-" + UUID.randomUUID() + "@example.com";
        var registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andExpect(cookie().httpOnly("SUPERMAIL_SESSION", true))
                .andReturn();

        mockMvc.perform(get("/api/v1/auth/session")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        mockMvc.perform(get("/api/v1/test/protected")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value(email));

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION")))
                .andExpect(status().isForbidden());

        var csrf = mockMvc.perform(get("/api/v1/auth/csrf")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION")))
                .andExpect(status().isOk())
                .andReturn();

        mockMvc.perform(post("/api/v1/auth/logout")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION"))
                        .cookie(csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrf.getResponse().getContentAsString()))
                .andExpect(status().isNoContent())
                .andExpect(cookie().maxAge("SUPERMAIL_SESSION", 0));

        mockMvc.perform(get("/api/v1/auth/session")
                        .cookie(registered.getResponse().getCookie("SUPERMAIL_SESSION")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void loginDoesNotRevealWhetherEmailExists() throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"wrong-password\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("INVALID_CREDENTIALS"));
    }

    @Test
    void registerReportsDuplicateEmailWithoutCreatingSession() throws Exception {
        String email = "duplicate-" + UUID.randomUUID() + "@example.com";
        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("EMAIL_ALREADY_REGISTERED"))
                .andExpect(jsonPath("$.message").value("该邮箱已注册。"))
                .andExpect(cookie().doesNotExist("SUPERMAIL_SESSION"));
    }

    @RestController
    static class ProtectedProbeController {
        @GetMapping("/api/v1/test/protected")
        java.util.Map<String, String> protectedRoute(org.springframework.security.core.Authentication authentication) {
            return java.util.Map.of("email", authentication.getName());
        }
    }
}
