package com.supermail.ai.client;

import com.supermail.ai.client.OpenAiChatRequest.ChatMessage;
import com.supermail.ai.client.OpenAiChatRequest.ResponseFormat;
import com.supermail.ai.settings.AiCredentials;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpTimeoutException;
import java.net.UnknownHostException;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.apache.hc.client5.http.DnsResolver;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequest;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.http.client.HttpComponentsClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class OpenAiCompatibleClient {
    private static final int MAX_RESPONSE_BYTES = 2 * 1024 * 1024;
    private final RestClient.Builder clientBuilder;
    private final AiDestinationValidator destinationValidator;

    public OpenAiCompatibleClient(RestClient.Builder clientBuilder, AiDestinationValidator destinationValidator) {
        this.clientBuilder = clientBuilder;
        this.destinationValidator = destinationValidator;
    }

    public String complete(AiCredentials credentials, AiOperation operation, List<ChatMessage> messages,
            double temperature, int maxTokens) {
        Objects.requireNonNull(credentials);
        Objects.requireNonNull(operation);
        Objects.requireNonNull(messages);
        try {
            validateApiKey(credentials.apiKey());
            ValidatedAiDestination destination = destinationValidator.validate(credentials.baseUrl());
            try (CloseableHttpClient httpClient = pinnedHttpClient(destination)) {
                OpenAiChatResponse response = client(credentials, destination, httpClient).post()
                        .uri("/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                    .body(request(credentials.model(), operation, messages, temperature, maxTokens))
                        .retrieve()
                        .onStatus(status -> status.isError(), (request, upstream) -> {
                            throw statusException(upstream.getStatusCode().value());
                        })
                        .body(OpenAiChatResponse.class);
                return content(response);
            }
        } catch (AiServiceException exception) {
            throw exception;
        } catch (AiDestinationValidationException exception) {
            throw destinationBlocked();
        } catch (ResourceAccessException exception) {
            throw resourceException(exception);
        } catch (IOException exception) {
            throw connectionFailed();
        } catch (RestClientException exception) {
            throw responseInvalid();
        } catch (IllegalArgumentException exception) {
            throw unauthorized();
        }
    }

    private static OpenAiChatRequest request(String model, AiOperation operation, List<ChatMessage> messages,
            double temperature, int maxTokens) {
        boolean structured = operation == AiOperation.POLISH || operation == AiOperation.SUMMARY;
        ResponseFormat responseFormat = structured ? new ResponseFormat("json_object") : null;
        Boolean enableThinking = structured && model.toLowerCase(java.util.Locale.ROOT).contains("qwen")
                ? Boolean.FALSE : null;
        return new OpenAiChatRequest(model, messages, temperature, maxTokens, responseFormat, enableThinking);
    }

    private RestClient client(AiCredentials credentials, ValidatedAiDestination destination,
            CloseableHttpClient httpClient) {
        Duration timeout = credentials.timeout();
        HttpComponentsClientHttpRequestFactory requestFactory = new HttpComponentsClientHttpRequestFactory(httpClient);
        requestFactory.setConnectTimeout(timeout);
        requestFactory.setReadTimeout(timeout);
        return clientBuilder.clone()
                .baseUrl(destination.baseUri().toString())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + credentials.apiKey())
                .requestFactory(new LimitedResponseRequestFactory(requestFactory, MAX_RESPONSE_BYTES))
                .build();
    }

    private static CloseableHttpClient pinnedHttpClient(ValidatedAiDestination destination) {
        var connectionManager = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new PinnedDnsResolver(destination.host(), destination.addresses()))
                .build();
        return HttpClients.custom()
                .setConnectionManager(connectionManager)
                .disableRedirectHandling()
                .build();
    }

    private static String content(OpenAiChatResponse response) {
        if (response == null || response.choices() == null || response.choices().isEmpty()
                || response.choices().getFirst() == null || response.choices().getFirst().message() == null
                || response.choices().getFirst().message().content() == null
                || response.choices().getFirst().message().content().isBlank()) {
            throw responseInvalid();
        }
        return response.choices().getFirst().message().content();
    }

    private static AiServiceException statusException(int status) {
        return switch (status) {
            case 401, 403 -> unauthorized();
            case 404 -> new AiServiceException("AI_MODEL_NOT_FOUND", "服务地址或模型不存在", HttpStatus.NOT_FOUND);
            case 429 -> new AiServiceException("AI_RATE_LIMITED", "模型服务请求过于频繁，请稍后重试", HttpStatus.TOO_MANY_REQUESTS);
            default -> new AiServiceException("AI_SERVICE_UNAVAILABLE", "模型服务暂时不可用，请稍后重试", HttpStatus.BAD_GATEWAY);
        };
    }

    private static void validateApiKey(String apiKey) {
        if (apiKey == null || apiKey.isBlank() || apiKey.chars().anyMatch(Character::isISOControl)) {
            throw unauthorized();
        }
    }

    private static AiServiceException unauthorized() {
        return new AiServiceException("AI_UNAUTHORIZED", "API Key 无效或服务无权限", HttpStatus.UNAUTHORIZED);
    }

    private static AiServiceException destinationBlocked() {
        return new AiServiceException("AI_DESTINATION_BLOCKED", "AI 服务地址不允许访问", HttpStatus.BAD_REQUEST);
    }

    private static AiServiceException connectionFailed() {
        return new AiServiceException("AI_CONNECTION_FAILED", "无法连接模型服务，请检查服务地址和网络", HttpStatus.BAD_GATEWAY);
    }

    private static AiServiceException resourceException(ResourceAccessException exception) {
        if (hasCause(exception, HttpTimeoutException.class) || hasCause(exception, java.net.SocketTimeoutException.class)
                || hasCause(exception, java.io.InterruptedIOException.class)) {
            return new AiServiceException("AI_TIMEOUT", "模型响应超时，请稍后重试或调整超时设置", HttpStatus.GATEWAY_TIMEOUT);
        }
        if (hasCause(exception, ResponseTooLargeException.class)) {
            return responseInvalid();
        }
        return connectionFailed();
    }

    private static boolean hasCause(Throwable exception, Class<? extends Throwable> type) {
        for (Throwable current = exception; current != null; current = current.getCause()) {
            if (type.isInstance(current)) {
                return true;
            }
        }
        return false;
    }

    private static AiServiceException responseInvalid() {
        return new AiServiceException("AI_RESPONSE_INVALID", "模型返回格式无法识别，请重试或更换模型", HttpStatus.BAD_GATEWAY);
    }

    private static final class PinnedDnsResolver implements DnsResolver {
        private final String host;
        private final InetAddress[] addresses;

        private PinnedDnsResolver(String host, InetAddress[] addresses) {
            this.host = canonicalHost(host);
            this.addresses = addresses.clone();
        }

        @Override
        public InetAddress[] resolve(String host) throws UnknownHostException {
            if (!this.host.equals(canonicalHost(host))) {
                throw new UnknownHostException(host);
            }
            return addresses.clone();
        }

        @Override
        public String resolveCanonicalHostname(String host) throws UnknownHostException {
            if (!this.host.equals(canonicalHost(host))) {
                throw new UnknownHostException(host);
            }
            return this.host;
        }

        private static String canonicalHost(String host) {
            String canonical = host.toLowerCase(Locale.ROOT);
            return canonical.endsWith(".") ? canonical.substring(0, canonical.length() - 1) : canonical;
        }
    }

    private static final class LimitedResponseRequestFactory implements ClientHttpRequestFactory {
        private final ClientHttpRequestFactory delegate;
        private final int maxBytes;

        private LimitedResponseRequestFactory(ClientHttpRequestFactory delegate, int maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public ClientHttpRequest createRequest(URI uri, HttpMethod method) throws IOException {
            ClientHttpRequest request = delegate.createRequest(uri, method);
            return new ClientHttpRequest() {
                @Override
                public ClientHttpResponse execute() throws IOException {
                    return new LimitedClientHttpResponse(request.execute(), maxBytes);
                }

                @Override
                public HttpMethod getMethod() {
                    return request.getMethod();
                }

                @Override
                public URI getURI() {
                    return request.getURI();
                }

                @Override
                public java.util.Map<String, Object> getAttributes() {
                    return request.getAttributes();
                }

                @Override
                public HttpHeaders getHeaders() {
                    return request.getHeaders();
                }

                @Override
                public java.io.OutputStream getBody() throws IOException {
                    return request.getBody();
                }
            };
        }
    }

    private static final class LimitedClientHttpResponse implements ClientHttpResponse {
        private final ClientHttpResponse delegate;
        private final int maxBytes;

        private LimitedClientHttpResponse(ClientHttpResponse delegate, int maxBytes) {
            this.delegate = delegate;
            this.maxBytes = maxBytes;
        }

        @Override
        public org.springframework.http.HttpStatusCode getStatusCode() throws IOException {
            return delegate.getStatusCode();
        }

        @Override
        public String getStatusText() throws IOException {
            return delegate.getStatusText();
        }

        @Override
        public HttpHeaders getHeaders() {
            return delegate.getHeaders();
        }

        @Override
        public InputStream getBody() throws IOException {
            return new LimitedInputStream(delegate.getBody(), maxBytes);
        }

        @Override
        public void close() {
            delegate.close();
        }
    }

    private static final class LimitedInputStream extends FilterInputStream {
        private final int maxBytes;
        private int bytesRead;

        private LimitedInputStream(InputStream input, int maxBytes) {
            super(input);
            this.maxBytes = maxBytes;
        }

        @Override
        public int read() throws IOException {
            int value = super.read();
            if (value != -1) {
                count(1);
            }
            return value;
        }

        @Override
        public int read(byte[] bytes, int offset, int length) throws IOException {
            int read = super.read(bytes, offset, length);
            if (read > 0) {
                count(read);
            }
            return read;
        }

        private void count(int read) throws ResponseTooLargeException {
            bytesRead += read;
            if (bytesRead > maxBytes) {
                throw new ResponseTooLargeException();
            }
        }
    }

    private static final class ResponseTooLargeException extends IOException {
    }
}
