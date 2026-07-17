package com.supermail.message;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.flyway.enabled=true")
@AutoConfigureMockMvc
class MailMessageControllerIT {
    @Autowired private MockMvc mockMvc;
    @MockBean private com.supermail.provider.imap.ImapSmtpProviderAdapter providerAdapter;

    @Test
    void syncsListsReadsAndSendsMailForTheAuthenticatedUser() throws Exception {
        String email = "messages-" + UUID.randomUUID() + "@example.com";
        var session = mockMvc.perform(post("/api/v1/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"%s\",\"password\":\"correct-horse-battery\"}".formatted(email)))
                .andExpect(status().isCreated()).andReturn().getResponse().getCookie("SUPERMAIL_SESSION");
        var csrfResponse = mockMvc.perform(get("/api/v1/auth/csrf").cookie(session))
                .andExpect(status().isOk()).andReturn().getResponse();
        String csrf = csrfResponse.getContentAsString();
        var csrfCookie = csrfResponse.getCookie("XSRF-TOKEN");
        var account = mockMvc.perform(post("/api/v1/accounts/imap").cookie(session, csrfCookie)
                        .header("X-XSRF-TOKEN", csrf).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"mail@example.com\",\"username\":\"alice\",\"password\":\"app-password\",\"imapHost\":\"imap.example.com\",\"imapPort\":993,\"smtpHost\":\"smtp.example.com\",\"smtpPort\":465}"))
                .andExpect(status().isCreated()).andReturn();
        String accountId = com.jayway.jsonpath.JsonPath.read(account.getResponse().getContentAsString(), "$.id");
        String encodedSender = jakarta.mail.internet.MimeUtility.encodeText("服务通知", "GBK", "B")
                + " <sender@example.com>";
        String encodedRecipient = jakarta.mail.internet.MimeUtility.encodeText("安文", "GBK", "B")
                + " <mail@example.com>";
        String encodedSubject = jakarta.mail.internet.MimeUtility.encodeText("收件箱主题", "GBK", "B");
        when(providerAdapter.readInbox(any(), any(), any(Integer.class))).thenReturn(java.util.List.of(
                new com.supermail.provider.imap.InboundMessage(1L, encodedSender, encodedRecipient,
                        encodedSubject, "收件箱正文", "<table><tr><td>收件箱正文</td></tr></table>",
                        java.time.Instant.parse("2026-07-15T09:00:00Z"), false)));

        mockMvc.perform(post("/api/v1/accounts/{accountId}/messages/sync", accountId).cookie(session, csrfCookie)
                        .header("X-XSRF-TOKEN", csrf))
                .andExpect(status().isOk()).andExpect(jsonPath("$.messageCount").value(1));
        var listed = mockMvc.perform(get("/api/v1/messages").cookie(session).param("folder", "INBOX").param("accountId", accountId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].subject").value("收件箱主题"))
                .andExpect(jsonPath("$[0].fromAddress").value("服务通知 <sender@example.com>"))
                .andExpect(jsonPath("$[0].bodyHtml").doesNotExist()).andReturn();
        String messageId = com.jayway.jsonpath.JsonPath.read(listed.getResponse().getContentAsString(), "$[0].id");
        mockMvc.perform(get("/api/v1/messages/{messageId}", messageId).cookie(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.toAddresses").value("安文 <mail@example.com>"))
                .andExpect(jsonPath("$.bodyText").value("收件箱正文"))
                .andExpect(jsonPath("$.bodyHtml").value("<table><tr><td>收件箱正文</td></tr></table>"));
        mockMvc.perform(post("/api/v1/messages/send").cookie(session, csrfCookie).header("X-XSRF-TOKEN", csrf)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"accountId\":\"%s\",\"to\":\"receiver@example.com\",\"cc\":\"copy@example.com\",\"bcc\":\"secret@example.com\",\"subject\":\"问候\",\"bodyText\":\"你好\",\"bodyHtml\":\"<strong>你好</strong>\"}".formatted(accountId)))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.folder").value("SENT"));
        var sentMessage = org.mockito.ArgumentCaptor.forClass(com.supermail.provider.imap.OutboundMessage.class);
        verify(providerAdapter).send(any(), any(), sentMessage.capture());
        assertThat(sentMessage.getValue().ccAddress()).isEqualTo("copy@example.com");
        assertThat(sentMessage.getValue().bccAddress()).isEqualTo("secret@example.com");
        assertThat(sentMessage.getValue().bodyHtml()).isEqualTo("<strong>你好</strong>");
    }
}
