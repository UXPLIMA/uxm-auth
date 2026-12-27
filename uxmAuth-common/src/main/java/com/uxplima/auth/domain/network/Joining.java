package com.uxplima.auth.domain.network;

import java.util.Locale;
import java.util.Objects;

public enum Joining {
    AUTO,
    ALWAYS,
    NEVER;

    public static Joining parse(String written) {
        return switch (Objects.requireNonNull(written, "written").trim().toLowerCase(Locale.ROOT)) {
            case "auto" -> AUTO;
            case "true" -> ALWAYS;
            case "false" -> NEVER;
            default ->
                throw new IllegalArgumentException(
                        "network.enabled is " + written + ", and this plugin knows auto, true, false");
        };
    }
}
