package com.uxplima.auth.domain.hash;

import java.util.Objects;

public record PasswordHash(String encoded) {

    public PasswordHash {
        Objects.requireNonNull(encoded, "encoded");
        if (encoded.isEmpty()) {
            throw new IllegalArgumentException("a hash is never empty");
        }
    }

    @Override
    public String toString() {
        return "PasswordHash[hidden]";
    }
}
