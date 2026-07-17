package com.supermail.ai.client;

import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

public final class AiDestinationValidator {
    private static final Set<Integer> SAFE_PORTS = Set.of(80, 443);
    private static final Set<String> INTERNAL_SUFFIXES = Set.of(
            ".localhost", ".local", ".internal", ".home", ".lan", ".corp");

    private final HostResolver resolver;
    private final boolean allowLocalDestinations;

    public AiDestinationValidator(HostResolver resolver, boolean allowLocalDestinations) {
        this.resolver = Objects.requireNonNull(resolver);
        this.allowLocalDestinations = allowLocalDestinations;
    }

    public ValidatedAiDestination validate(String baseUrl) {
        URI uri = parse(baseUrl);
        String host = normalizedHost(uri.getHost());
        if (host == null || host.isBlank() || (!allowLocalDestinations && isInternalName(host))) {
            throw new AiDestinationValidationException();
        }

        int effectivePort = uri.getPort() >= 0 ? uri.getPort() : defaultPort(uri.getScheme());
        if (!allowLocalDestinations && !SAFE_PORTS.contains(effectivePort)) {
            throw new AiDestinationValidationException();
        }

        InetAddress[] addresses = resolve(host);
        if (addresses.length == 0) {
            throw new AiDestinationValidationException();
        }
        if (!allowLocalDestinations
                && (isIpv4MappedLiteral(host) || java.util.Arrays.stream(addresses).anyMatch(address -> !isPublic(address)))) {
            throw new AiDestinationValidationException();
        }
        return new ValidatedAiDestination(normalize(uri), host, addresses);
    }

    private InetAddress[] resolve(String host) {
        try {
            InetAddress[] addresses = resolver.resolve(host);
            return addresses == null ? new InetAddress[0] : addresses.clone();
        } catch (UnknownHostException | SecurityException exception) {
            throw new AiDestinationValidationException(exception);
        }
    }

    private static URI parse(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) {
            throw new AiDestinationValidationException();
        }
        try {
            URI uri = URI.create(baseUrl.strip());
            String scheme = uri.getScheme();
            if (scheme == null || !(scheme.equalsIgnoreCase("http") || scheme.equalsIgnoreCase("https"))
                    || uri.getRawUserInfo() != null || uri.getRawQuery() != null || uri.getRawFragment() != null) {
                throw new AiDestinationValidationException();
            }
            return uri;
        } catch (AiDestinationValidationException exception) {
            throw exception;
        } catch (IllegalArgumentException exception) {
            throw new AiDestinationValidationException(exception);
        }
    }

    private static URI normalize(URI uri) {
        String value = uri.toString();
        while (value.endsWith("/")) {
            value = value.substring(0, value.length() - 1);
        }
        return URI.create(value);
    }

    private static String normalizedHost(String host) {
        if (host == null) {
            return null;
        }
        if (host.startsWith("[") && host.endsWith("]")) {
            return host.substring(1, host.length() - 1);
        }
        return host;
    }

    private static int defaultPort(String scheme) {
        return scheme.equalsIgnoreCase("https") ? 443 : 80;
    }

    private static boolean isInternalName(String host) {
        String lower = host.toLowerCase(Locale.ROOT);
        if (lower.equals("localhost") || INTERNAL_SUFFIXES.stream().anyMatch(lower::endsWith)) {
            return true;
        }
        return lower.indexOf('.') < 0 && lower.indexOf(':') < 0 && !lower.chars().allMatch(Character::isDigit);
    }

    private static boolean isIpv4MappedLiteral(String host) {
        return host.toLowerCase(Locale.ROOT).contains("::ffff:");
    }

    private static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        if (address instanceof Inet4Address ipv4) {
            return isPublicIpv4(ipv4.getAddress());
        }
        if (address instanceof Inet6Address ipv6) {
            return isPublicIpv6(ipv6.getAddress());
        }
        return false;
    }

    private static boolean isPublicIpv4(byte[] address) {
        int first = Byte.toUnsignedInt(address[0]);
        int second = Byte.toUnsignedInt(address[1]);
        if (first == 0 || first == 10 || first == 127 || first >= 224) {
            return false;
        }
        if (first == 100 && second >= 64 && second <= 127) {
            return false;
        }
        if (first == 169 && second == 254) {
            return false;
        }
        if (first == 172 && second >= 16 && second <= 31) {
            return false;
        }
        if (first == 192 && (second == 0 || second == 168)) {
            return false;
        }
        if (first == 198 && (second == 18 || second == 19 || second == 51)) {
            return false;
        }
        return !(first == 203 && second == 0 && Byte.toUnsignedInt(address[2]) == 113);
    }

    private static boolean isPublicIpv6(byte[] address) {
        if ((Byte.toUnsignedInt(address[0]) & 0xe0) != 0x20) {
            return false;
        }
        return !hasPrefix(address, new int[]{0x20, 0x01, 0x0d, 0xb8}, 32)
                && !hasPrefix(address, new int[]{0x20, 0x01, 0x00, 0x02}, 48)
                && !hasPrefix(address, new int[]{0x20, 0x01, 0x00, 0x10}, 28);
    }

    private static boolean hasPrefix(byte[] address, int[] prefixBytes, int prefixBits) {
        int completeBytes = prefixBits / 8;
        for (int index = 0; index < completeBytes; index++) {
            if (Byte.toUnsignedInt(address[index]) != prefixBytes[index]) {
                return false;
            }
        }
        int remainingBits = prefixBits % 8;
        if (remainingBits == 0) {
            return true;
        }
        int mask = 0xff << (8 - remainingBits);
        return (Byte.toUnsignedInt(address[completeBytes]) & mask) == (prefixBytes[completeBytes] & mask);
    }
}
