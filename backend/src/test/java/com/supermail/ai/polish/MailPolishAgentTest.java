package com.supermail.ai.polish;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supermail.ai.client.AiOperation;
import com.supermail.ai.client.OpenAiChatRequest.ChatMessage;
import com.supermail.ai.client.OpenAiCompatibleClient;
import com.supermail.ai.common.AiJsonResponseParser;
import com.supermail.ai.polish.dto.PolishRequest;
import com.supermail.ai.settings.AiCredentials;
import com.supermail.ai.settings.AiSettingsService;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MailPolishAgentTest {
    private final AiSettingsService settings = mock(AiSettingsService.class);
    private final OpenAiCompatibleClient client = mock(OpenAiCompatibleClient.class);
    private final MailPolishAgent agent = new MailPolishAgent(settings, client,
            new AiJsonResponseParser(new ObjectMapper()), new PolishedHtmlSanitizer());
    private final UUID userId = UUID.randomUUID();
    private final AiCredentials credentials = new AiCredentials("https://ai.example.com", "test-model", "sk-secret",
            Duration.ofSeconds(30));

    @Test
    void sendsRequiredPromptConstraintsAndReturnsSanitizedModelJson() {
        when(settings.credentials(userId)).thenReturn(credentials);
        String notes = java.util.stream.IntStream.range(0, 9)
                .mapToObj(index -> index == 1 ? "\"%s\"".formatted("x".repeat(201)) : "\"note-%d\"".formatted(index))
                .collect(java.util.stream.Collectors.joining(","));
        when(client.complete(eq(credentials), eq(AiOperation.POLISH), any(), eq(0.2), eq(3000))).thenReturn("""
                {"bodyText":"Polished body","bodyHtml":"<p onclick=\\\"alert(1)\\\"><strong>Polished</strong><script>alert(1)</script></p>",
                "changeNotes":[%s]}
                """.formatted(notes));

        var response = agent.polish(userId, new PolishRequest("Subject", "Original body", "<p>Original body</p>"));

        assertThat(response.bodyText()).isEqualTo("Polished body");
        assertThat(response.bodyHtml()).isEqualTo("<p><strong>Polished</strong></p>");
        assertThat(response.changeNotes()).hasSize(8);
        assertThat(response.changeNotes().get(1)).hasSize(200);
        ArgumentCaptor<List<ChatMessage>> messages = ArgumentCaptor.forClass(List.class);
        verify(client).complete(eq(credentials), eq(AiOperation.POLISH), messages.capture(), eq(0.2), eq(3000));
        String systemPrompt = messages.getValue().getFirst().content();
        assertThat(systemPrompt).contains(
                "保持原意与事实，不补充原文没有的信息",
                "一级使用“1 标题”，二级使用“1.1 标题”，三级使用“1.1.1 标题”",
                "不得使用“一、”“（一）”或任何项目符号；编号仅可使用 1、1.1、1.1.1。",
                "只返回 JSON");
    }

    @Test
    void rejectsBlankBodyBeforeCallingTheModel() {
        assertThatThrownBy(() -> agent.polish(userId, new PolishRequest("Subject", "  ", null)))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(settings, client);
    }

    @Test
    void rejectsBodyOverConfiguredCharacterMaximumBeforeCallingTheModel() {
        assertThatThrownBy(() -> agent.polish(userId, new PolishRequest("Subject", "x".repeat(50_001), null)))
                .isInstanceOf(IllegalArgumentException.class);

        verifyNoInteractions(settings, client);
    }
}
