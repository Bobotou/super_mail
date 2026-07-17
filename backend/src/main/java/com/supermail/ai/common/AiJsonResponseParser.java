package com.supermail.ai.common;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.supermail.ai.client.AiServiceException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AiJsonResponseParser {
    private final ObjectMapper objectMapper;

    public AiJsonResponseParser(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public JsonNode parse(String response) {
        try {
            JsonNode result = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(jsonDocument(response));
            if (result == null || !result.isObject()) {
                throw invalidResponse();
            }
            return result;
        } catch (JsonProcessingException exception) {
            throw invalidResponse();
        }
    }

    private static String jsonDocument(String response) {
        if (response == null) {
            throw invalidResponse();
        }
        String candidate = response.strip();
        if (!candidate.startsWith("```")) {
            return candidate;
        }

        int openingLineEnd = candidate.indexOf('\n');
        int closingLineStart = candidate.lastIndexOf('\n');
        if (openingLineEnd < 0 || closingLineStart <= openingLineEnd) {
            throw invalidResponse();
        }
        String openingFence = candidate.substring(0, openingLineEnd).strip();
        String closingFence = candidate.substring(closingLineStart + 1);
        if (!(openingFence.equals("```") || openingFence.equals("```json")) || !closingFence.equals("```")) {
            throw invalidResponse();
        }
        return candidate.substring(openingLineEnd + 1, closingLineStart).strip();
    }

    private static AiServiceException invalidResponse() {
        return new AiServiceException("AI_RESPONSE_INVALID", "模型返回格式无法识别，请重试或更换模型", HttpStatus.BAD_GATEWAY);
    }
}
