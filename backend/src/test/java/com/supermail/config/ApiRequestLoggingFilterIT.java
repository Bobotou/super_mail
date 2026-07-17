package com.supermail.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ExtendWith(OutputCaptureExtension.class)
@TestPropertySource(properties = "logging.level.com.supermail.config.ApiRequestLoggingFilter=DEBUG")
class ApiRequestLoggingFilterIT {
    @Autowired
    private MockMvc mockMvc;

    @Test
    void logsApiRequestSummaryAtDebugLevel(CapturedOutput output) throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk());

        assertThat(output.getOut())
                .contains("api_request method=GET path=/api/v1/health status=200")
                .contains("durationMs=");
    }

    @Test
    void doesNotLogCallerControlledSecretsFromHeadersOrRequestData(CapturedOutput output) throws Exception {
        mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(org.springframework.http.MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"nobody@example.com\",\"password\":\"request-body-secret\"}")
                        .header("Authorization", "Bearer authorization-secret")
                        .header("X-Request-ID", "Bearer request-id-secret"))
                .andExpect(status().isUnauthorized())
                .andExpect(header().exists("X-Request-ID"));

        assertThat(output.getOut())
                .doesNotContain("request-body-secret")
                .doesNotContain("authorization-secret")
                .doesNotContain("request-id-secret")
                .doesNotContain("Bearer");
    }
}
