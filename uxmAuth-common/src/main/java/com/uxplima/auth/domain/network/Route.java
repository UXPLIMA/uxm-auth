package com.uxplima.auth.domain.network;

import java.util.Objects;

public record Route(String host, String server) {
    public Route {
        Objects.requireNonNull(host, "host");
        Objects.requireNonNull(server, "server");
    }
}
