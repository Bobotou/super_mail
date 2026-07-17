package com.supermail.ai.client;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.util.Map;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AiDestinationValidatorTest {
    private static final InetAddress PUBLIC_IPV4 = address("93.184.216.34");
    private static final InetAddress PUBLIC_IPV6 = address("2606:4700:4700::1111");

    @Test
    void acceptsOnlyHttpAndHttpsPublicDestinationsOnSafePorts() {
        AiDestinationValidator validator = validator(Map.of(
                "api.example.com", new InetAddress[]{PUBLIC_IPV4, PUBLIC_IPV6}));

        ValidatedAiDestination https = validator.validate(" https://api.example.com/ ");
        ValidatedAiDestination http = validator.validate("http://api.example.com:80");

        assertThat(https.baseUri().toString()).isEqualTo("https://api.example.com");
        assertThat(https.host()).isEqualTo("api.example.com");
        assertThat(https.addresses()).containsExactly(PUBLIC_IPV4, PUBLIC_IPV6);
        assertThat(http.baseUri().toString()).isEqualTo("http://api.example.com:80");
        assertThatThrownBy(() -> validator.validate("ftp://api.example.com"))
                .isInstanceOf(AiDestinationValidationException.class);
        assertThatThrownBy(() -> validator.validate("https://api.example.com:22"))
                .isInstanceOf(AiDestinationValidationException.class);
    }

    @Test
    void rejectsLoopbackPrivateLinkLocalMulticastUnspecifiedAndReservedIpv4() {
        AiDestinationValidator validator = validator(Map.of());

        assertBlocked(validator,
                "http://127.0.0.1",
                "http://2130706433",
                "http://10.0.0.1",
                "http://172.16.0.1",
                "http://192.168.0.1",
                "http://169.254.169.254",
                "http://224.0.0.1",
                "http://0.0.0.0",
                "http://100.64.0.1",
                "http://192.0.2.1",
                "http://198.18.0.1");
    }

    @Test
    void rejectsIpv6LoopbackUlaLinkLocalMulticastUnspecifiedAndMappedIpv4() {
        AiDestinationValidator validator = validator(Map.of());

        assertBlocked(validator,
                "http://[::1]",
                "http://[fc00::1]",
                "http://[fd12:3456::1]",
                "http://[fe80::1]",
                "http://[ff02::1]",
                "http://[::]",
                "http://[::ffff:127.0.0.1]",
                "http://[::ffff:192.168.1.1]",
                "http://[2001:db8::1]");
    }

    @Test
    void rejectsLocalhostInternalDnsAndAnyMixedPrivateAnswer() {
        AiDestinationValidator validator = validator(Map.of(
                "service.internal", new InetAddress[]{address("10.1.2.3")},
                "mixed.example.com", new InetAddress[]{PUBLIC_IPV4, address("192.168.1.2")}));

        assertBlocked(validator,
                "http://localhost",
                "http://mail.localhost",
                "http://service.internal",
                "https://mixed.example.com");
    }

    @Test
    void rejectsUnresolvableAndAmbiguousUriHostVariants() {
        AiDestinationValidator validator = new AiDestinationValidator(host -> {
            throw new UnknownHostException(host);
        }, false);

        assertBlocked(validator,
                "https://missing.example.com",
                "http://127.1",
                "http://user@example.com",
                "http://example.com/path?target=http://127.0.0.1");
    }

    @Test
    void developmentOverrideAllowsLocalCompatibilityDestinationsAndCustomPorts() {
        AiDestinationValidator validator = new AiDestinationValidator(
                host -> new InetAddress[]{address("127.0.0.1")}, true);

        ValidatedAiDestination destination = validator.validate("http://localhost:11434/");

        assertThat(destination.baseUri().toString()).isEqualTo("http://localhost:11434");
        assertThat(destination.addresses()).containsExactly(address("127.0.0.1"));
    }

    private static AiDestinationValidator validator(Map<String, InetAddress[]> dns) {
        return new AiDestinationValidator(host -> {
            InetAddress[] addresses = dns.get(host);
            if (addresses != null) {
                return addresses;
            }
            return InetAddress.getAllByName(host);
        }, false);
    }

    private static void assertBlocked(AiDestinationValidator validator, String... urls) {
        for (String url : urls) {
            assertThatThrownBy(() -> validator.validate(url))
                    .as(url)
                    .isInstanceOf(AiDestinationValidationException.class);
        }
    }

    private static InetAddress address(String value) {
        try {
            return InetAddress.getByName(value);
        } catch (UnknownHostException exception) {
            throw new AssertionError(exception);
        }
    }
}
