package com.supermail.ai.common;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.supermail.ai.client.AiServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiJsonResponseParserTest {
    private final AiJsonResponseParser parser = new AiJsonResponseParser(new ObjectMapper());

    @Test
    void parsesRawJsonWithSurroundingWhitespace() {
        var result = parser.parse("  \n {\"bodyText\":\"Hello\"} \t");

        assertThat(result.path("bodyText").asText()).isEqualTo("Hello");
    }

    @Test
    void parsesJsonInsideCompleteMarkdownFenceWithSurroundingWhitespace() {
        var result = parser.parse(" \n```json\n{\"bodyText\":\"Hello\"}\n```\t ");

        assertThat(result.path("bodyText").asText()).isEqualTo("Hello");
    }

    @Test
    void parsesJsonInsideCompleteUnlabelledMarkdownFence() {
        var result = parser.parse("```\n{\"bodyText\":\"Hello\"}\n```");

        assertThat(result.path("bodyText").asText()).isEqualTo("Hello");
    }

    @Test
    void rejectsProseBeforeOrAfterRawJson() {
        assertInvalid(() -> parser.parse("Here is the result: {\"bodyText\":\"Hello\"}"));
        assertInvalid(() -> parser.parse("{\"bodyText\":\"Hello\"} Thank you."));
    }

    @Test
    void rejectsProseBeforeOrAfterJsonFence() {
        assertInvalid(() -> parser.parse("Here is the result:\n```json\n{\"bodyText\":\"Hello\"}\n```"));
        assertInvalid(() -> parser.parse("```json\n{\"bodyText\":\"Hello\"}\n```\nThank you."));
    }

    @Test
    void rejectsIncompleteOrInlineJsonFence() {
        assertInvalid(() -> parser.parse("```json\n{\"bodyText\":\"Hello\"}"));
        assertInvalid(() -> parser.parse("```json\n{\"bodyText\":\"Hello\"}```"));
    }

    @Test
    void rejectsNonJsonModelOutputWithStableError() {
        assertInvalid(() -> parser.parse("I cannot comply"));
    }

    private static void assertInvalid(org.assertj.core.api.ThrowableAssert.ThrowingCallable invocation) {
        assertThatThrownBy(invocation)
                .isInstanceOfSatisfying(AiServiceException.class, exception -> {
                    assertThat(exception.code()).isEqualTo("AI_RESPONSE_INVALID");
                    assertThat(exception.status()).isEqualTo(HttpStatus.BAD_GATEWAY);
                    assertThat(exception.publicMessage()).isEqualTo("模型返回格式无法识别，请重试或更换模型");
                });
    }
}
