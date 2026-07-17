package com.supermail.account;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
class MailAccountControllerIT {
    @Autowired
    private MockMvc mockMvc;

    @MockBean
    private com.supermail.provider.imap.ImapSmtpProviderAdapter providerAdapter;

    @Test
    void addsAndListsOnlyTheAuthenticatedUsersAccountWithoutCredentialFields() throws Exception {
        String email = "account-" + UUID.randomUUID() + "@example.com";
        var registered = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated())
                .andReturn();
        var session = registered.getResponse().getCookie("SUPERMAIL_SESSION");
        var csrf = mockMvc.perform(get("/api/v1/auth/csrf").cookie(session))
                .andExpect(status().isOk())
                .andReturn();

        when(providerAdapter.discoverFolders(any(), any())).thenReturn(java.util.List.of(
                new com.supermail.provider.imap.DiscoveredFolder("INBOX", "Inbox")));

        var created = mockMvc.perform(post("/api/v1/accounts/imap")
                        .cookie(session, csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrf.getResponse().getContentAsString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mail@example.com\",\"username\":\"alice\",\"password\":\"app-password\",\"imapHost\":\"imap.example.com\",\"imapPort\":993,\"smtpHost\":\"smtp.example.com\",\"smtpPort\":465}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.providerType").value("IMAP_SMTP"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.encryptedSecret").doesNotExist())
                .andReturn();

        mockMvc.perform(post("/api/v1/accounts/imap")
                        .cookie(session, csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrf.getResponse().getContentAsString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"MAIL@example.com\",\"username\":\"alice\",\"password\":\"app-password\",\"imapHost\":\"imap.example.com\",\"imapPort\":993,\"smtpHost\":\"smtp.example.com\",\"smtpPort\":465}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("MAIL_ACCOUNT_ALREADY_CONNECTED"))
                .andExpect(jsonPath("$.message").value("该邮箱账号已连接。"));

        String accountId = com.jayway.jsonpath.JsonPath.read(created.getResponse().getContentAsString(), "$.id");
        mockMvc.perform(post("/api/v1/accounts/{accountId}/sync", accountId)
                        .cookie(session, csrf.getResponse().getCookie("XSRF-TOKEN"))
                        .header("X-XSRF-TOKEN", csrf.getResponse().getContentAsString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.folderCount").value(1));

        mockMvc.perform(get("/api/v1/accounts").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].email").value("mail@example.com"))
                .andExpect(jsonPath("$[0].password").doesNotExist())
                .andExpect(jsonPath("$[0].encryptedSecret").doesNotExist());

        mockMvc.perform(get("/api/v1/folders").cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].providerId").value("INBOX"));
    }
}
