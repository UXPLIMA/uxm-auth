package com.uxplima.auth.domain.network;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;

public record NetworkSecret(String encoded) {

    private static final int SHORTEST = 32;

    private static final int RANDOM_BYTES = 32;

    public NetworkSecret {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.length() < SHORTEST) {
            throw new IllegalArgumentException("a network secret is at least " + SHORTEST + " characters, got "
                    + encoded.length() + ". Copy the one the proxy wrote.");
        }
    }

    public static NetworkSecret generate() {
        byte[] bytes = new byte[RANDOM_BYTES];
        new SecureRandom().nextBytes(bytes);
        return new NetworkSecret(Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));
    }

    public static NetworkSecret parse(String written) {
        return new NetworkSecret(Objects.requireNonNull(written, "written").trim());
    }

    byte[] key() {
        return encoded.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    public String toString() {
        return "NetworkSecret[hidden]";
    }
}
