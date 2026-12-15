package com.uxplima.auth.domain.name;

import java.util.Locale;
import java.util.Objects;

public record PlayerName(String value) {

    public PlayerName {
        Objects.requireNonNull(value, "value");
        if (value.isBlank()) {
            throw new IllegalArgumentException("a name is never blank");
        }
    }

    public String key() {
        return value.toLowerCase(Locale.ROOT);
    }
}
