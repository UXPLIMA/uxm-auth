package com.uxplima.auth.domain.network;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public record NetworkSecret(String encoded) {

    private static final int SHORTEST = 32;

    private static final int RANDOM_BYTES = 32;

    private static final int SHORTEST_FORWARDING = 12;
    private static final String ALGORITHM = "HmacSHA256";
    private static final String FORWARDING_LABEL = "uxmauth network from velocity forwarding v1";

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

    public static Optional<NetworkSecret> fromForwarding(byte[] forwarding) {
        Objects.requireNonNull(forwarding, "forwarding");
        if (forwarding.length < SHORTEST_FORWARDING) {
            return Optional.empty();
        }
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(forwarding, ALGORITHM));
            byte[] made = mac.doFinal(FORWARDING_LABEL.getBytes(StandardCharsets.US_ASCII));
            return Optional.of(
                    new NetworkSecret(Base64.getUrlEncoder().withoutPadding().encodeToString(made)));
        } catch (GeneralSecurityException missing) {
            throw new IllegalStateException("This Java has no " + ALGORITHM + ", which every Java must have", missing);
        }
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
