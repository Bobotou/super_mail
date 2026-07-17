package com.supermail.ai.client;

import java.net.InetAddress;
import java.net.URI;
import java.util.Objects;

public record ValidatedAiDestination(URI baseUri, String host, InetAddress[] addresses) {
    public ValidatedAiDestination {
        Objects.requireNonNull(baseUri);
        Objects.requireNonNull(host);
        addresses = Objects.requireNonNull(addresses).clone();
    }

    @Override
    public InetAddress[] addresses() {
        return addresses.clone();
    }
}
