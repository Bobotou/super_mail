package com.supermail.ai.client;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.supermail.ai.client.OpenAiChatRequest.ChatMessage;
import com.supermail.ai.settings.AiCredentials;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OpenAiCompatibleClientTest {
    private static final ObjectMapper JSON = new ObjectMapper();
    private HttpServer server;

    @AfterEach
    void stopServer() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void sendsOpenAiCompatibleRequestAndReturnsAssistantContent() throws Exception {
        AtomicReference<String> path = new AtomicReference<>();
        AtomicReference<String> authorization = new AtomicReference<>();
        AtomicReference<JsonNode> requestBody = new AtomicReference<>();
        server = server(exchange -> {
            path.set(exchange.getRequestURI().getPath());
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            requestBody.set(JSON.readTree(exchange.getRequestBody()));
            respond(exchange, 200, """
                    {"id":"chatcmpl-1","model":"deepseek-chat","choices":[{"index":0,"message":{"role":"assistant","content":"连接成功"},"finish_reason":"stop"}]}
                    """);
        });

        String content = client().complete(credentials(Duration.ofSeconds(2)), AiOperation.CONNECTION_TEST,
                List.of(new ChatMessage("system", "system message"), new ChatMessage("user", "user message")), 0.2, 2000);

        assertThat(content).isEqualTo("连接成功");
        assertThat(path.get()).isEqualTo("/chat/completions");
        assertThat(authorization.get()).isEqualTo("Bearer sk-test");
        JsonNode body = requestBody.get();
        assertThat(body.path("model").asText()).isEqualTo("deepseek-chat");
        assertThat(body.path("messages").get(0).path("role").asText()).isEqualTo("system");
        assertThat(body.path("messages").get(0).path("content").asText()).isEqualTo("system message");
        assertThat(body.path("messages").get(1).path("role").asText()).isEqualTo("user");
        assertThat(body.path("messages").get(1).path("content").asText()).isEqualTo("user message");
        assertThat(body.path("temperature").asDouble()).isEqualTo(0.2);
        assertThat(body.path("max_tokens").asInt()).isEqualTo(2000);
        assertThat(body.has("response_format")).isFalse();
        assertThat(body.has("enable_thinking")).isFalse();
    }

    @Test
    void requestsJsonModeAndDisablesThinkingForQwenStructuredOperations() throws Exception {
        AtomicReference<JsonNode> requestBody = new AtomicReference<>();
        server = server(exchange -> {
            requestBody.set(JSON.readTree(exchange.getRequestBody()));
            respond(exchange, 200,
                    "{\"choices\":[{\"message\":{\"content\":\"{\\\"bodyText\\\":\\\"ok\\\"}\"}}]}");
        });
        AiCredentials qwen = new AiCredentials("http://localhost:" + server.getAddress().getPort(),
                "Qwen3.6-35B-A3B", "sk-test", Duration.ofSeconds(2));

        client().complete(qwen, AiOperation.POLISH, List.of(new ChatMessage("user", "polish")), 0.2, 2000);

        JsonNode body = requestBody.get();
        assertThat(body.path("response_format").path("type").asText()).isEqualTo("json_object");
        assertThat(body.path("enable_thinking").asBoolean()).isFalse();
    }

    @Test
    void requestsStandardJsonModeWithoutQwenExtensionForOtherStructuredModels() throws Exception {
        AtomicReference<JsonNode> requestBody = new AtomicReference<>();
        server = server(exchange -> {
            requestBody.set(JSON.readTree(exchange.getRequestBody()));
            respond(exchange, 200,
                    "{\"choices\":[{\"message\":{\"content\":\"{\\\"overview\\\":\\\"ok\\\"}\"}}]}");
        });

        client().complete(credentials(Duration.ofSeconds(2)), AiOperation.SUMMARY,
                List.of(new ChatMessage("user", "summarize")), 0.1, 1000);

        JsonNode body = requestBody.get();
        assertThat(body.path("response_format").path("type").asText()).isEqualTo("json_object");
        assertThat(body.has("enable_thinking")).isFalse();
    }

    @Test
    void mapsUnauthorizedResponseWithoutExposingUpstreamBody() throws Exception {
        server = server(exchange -> respond(exchange, 401, "secret upstream failure"));

        assertError("AI_UNAUTHORIZED", "API Key 无效或服务无权限", HttpStatus.UNAUTHORIZED, () -> complete());
    }

    @Test
    void mapsMissingModelResponseWithoutExposingUpstreamBody() throws Exception {
        server = server(exchange -> respond(exchange, 404, "secret upstream failure"));

        assertError("AI_MODEL_NOT_FOUND", "服务地址或模型不存在", HttpStatus.NOT_FOUND, () -> complete());
    }

    @Test
    void mapsRateLimitedResponseWithoutExposingUpstreamBody() throws Exception {
        server = server(exchange -> respond(exchange, 429, "secret upstream failure"));

        assertError("AI_RATE_LIMITED", "模型服务请求过于频繁，请稍后重试", HttpStatus.TOO_MANY_REQUESTS,
                () -> complete());
    }

    @Test
    void mapsMalformedResponseToStableError() throws Exception {
        server = server(exchange -> respond(exchange, 200, "not json"));

        assertInvalidResponse(() -> complete());
    }

    @Test
    void mapsResponseWithoutChoicesToStableError() throws Exception {
        server = server(exchange -> respond(exchange, 200, "{\"model\":\"deepseek-chat\",\"choices\":[]}"));

        assertInvalidResponse(() -> complete());
    }

    @Test
    void rejectsResponsesLargerThanTwoMegabytes() throws Exception {
        String content = "x".repeat(2 * 1024 * 1024);
        server = server(exchange -> respond(exchange, 200,
                "{\"model\":\"deepseek-chat\",\"choices\":[{\"message\":{\"content\":\"" + content + "\"}}]}"));

        assertInvalidResponse(() -> complete());
    }

    @Test
    void mapsDelayedResponseToTimeout() throws Exception {
        server = server(exchange -> {
            try {
                Thread.sleep(250);
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
            }
            respond(exchange, 200, "{\"model\":\"deepseek-chat\",\"choices\":[{\"message\":{\"content\":\"连接成功\"}}]}");
        });

        assertError("AI_TIMEOUT", "模型响应超时，请稍后重试或调整超时设置", HttpStatus.GATEWAY_TIMEOUT,
                () -> client().complete(credentials(Duration.ofMillis(50)), AiOperation.CONNECTION_TEST,
                        List.of(new ChatMessage("user", "test")), 0.2, 20));
    }

    @Test
    void mapsIllegalAuthorizationHeaderWithoutExposingApiKey() {
        String apiKey = "sensitive-token\r\ninjected-header";
        AiCredentials credentials = new AiCredentials(
                "http://localhost:1", "deepseek-chat", apiKey, Duration.ofSeconds(2));

        assertError("AI_UNAUTHORIZED", "API Key 无效或服务无权限", HttpStatus.UNAUTHORIZED,
                () -> client().complete(credentials, AiOperation.CONNECTION_TEST,
                        List.of(new ChatMessage("user", "test")), 0.2, 20), apiKey, "Bearer");
    }

    @Test
    void revalidatesDnsBeforeEveryRequestAndBlocksRebinding() {
        Deque<InetAddress[]> answers = new ArrayDeque<>();
        answers.add(new InetAddress[]{address("93.184.216.34")});
        answers.add(new InetAddress[]{address("127.0.0.1")});
        AiDestinationValidator validator = new AiDestinationValidator(host -> answers.removeFirst(), false);
        validator.validate("https://model.example.com");
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(RestClient.builder(), validator);
        AiCredentials credentials = new AiCredentials(
                "https://model.example.com", "deepseek-chat", "sk-test", Duration.ofSeconds(2));

        assertError("AI_DESTINATION_BLOCKED", "AI 服务地址不允许访问", HttpStatus.BAD_REQUEST,
                () -> client.complete(credentials, AiOperation.CONNECTION_TEST,
                        List.of(new ChatMessage("user", "test")), 0.2, 20));
        assertThat(answers).isEmpty();
    }

    @Test
    void pinsTheValidatedDnsAnswerForTheActualConnection() throws Exception {
        server = server(exchange -> respond(exchange, 200,
                "{\"model\":\"deepseek-chat\",\"choices\":[{\"message\":{\"content\":\"连接成功\"}}]}"));
        AtomicInteger resolutions = new AtomicInteger();
        AiDestinationValidator validator = new AiDestinationValidator(host -> {
            resolutions.incrementAndGet();
            return new InetAddress[]{address("127.0.0.1")};
        }, true);
        OpenAiCompatibleClient client = new OpenAiCompatibleClient(RestClient.builder(), validator);

        String result = client.complete(credentials(Duration.ofSeconds(2)), AiOperation.CONNECTION_TEST,
                List.of(new ChatMessage("user", "test")), 0.2, 20);

        assertThat(result).isEqualTo("连接成功");
        assertThat(resolutions).hasValue(1);
    }

    private String complete() {
        return client().complete(credentials(Duration.ofSeconds(2)), AiOperation.CONNECTION_TEST,
                List.of(new ChatMessage("user", "test")), 0.2, 20);
    }

    private OpenAiCompatibleClient client() {
        return new OpenAiCompatibleClient(RestClient.builder(),
                new AiDestinationValidator(InetAddress::getAllByName, true));
    }

    private AiCredentials credentials(Duration timeout) {
        return new AiCredentials("http://localhost:" + server.getAddress().getPort() + "/", "deepseek-chat", "sk-test", timeout);
    }

    private HttpServer server(ExchangeHandler handler) throws IOException {
        HttpServer result = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        result.createContext("/chat/completions", exchange -> handler.handle(exchange));
        result.start();
        return result;
    }

    private static void respond(HttpExchange exchange, int status, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json");
        exchange.sendResponseHeaders(status, bytes.length);
        exchange.getResponseBody().write(bytes);
        exchange.close();
    }

    private static void assertInvalidResponse(ThrowingCall call) {
        assertError("AI_RESPONSE_INVALID", "模型返回格式无法识别，请重试或更换模型", HttpStatus.BAD_GATEWAY, call);
    }

    private static void assertError(String code, String publicMessage, HttpStatus status, ThrowingCall call,
            String... forbiddenText) {
        assertThatThrownBy(call::call)
                .isInstanceOfSatisfying(AiServiceException.class, exception -> {
                    assertThat(exception.code()).isEqualTo(code);
                    assertThat(exception.publicMessage()).isEqualTo(publicMessage);
                    assertThat(exception.status()).isEqualTo(status);
                    assertThat(exception.getMessage()).doesNotContain("secret upstream failure");
                    if (forbiddenText.length > 0) {
                        assertThat(exception.getMessage()).doesNotContain(forbiddenText);
                    }
                });
    }

    private static InetAddress address(String value) {
        try {
            return InetAddress.getByName(value);
        } catch (UnknownHostException exception) {
            throw new AssertionError(exception);
        }
    }

    @FunctionalInterface
    private interface ExchangeHandler {
        void handle(HttpExchange exchange) throws IOException;
    }

    @FunctionalInterface
    private interface ThrowingCall {
        void call();
    }
}
