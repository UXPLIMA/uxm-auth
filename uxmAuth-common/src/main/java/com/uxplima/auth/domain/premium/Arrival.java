package com.uxplima.auth.domain.premium;

import java.util.Objects;

public record Arrival(
        String typed,
        Holder holder,
        boolean otherCase,
        boolean asked,
        boolean failedBefore,
        boolean shared,
        String host) {
    public Arrival {
        Objects.requireNonNull(typed, "typed");
        Objects.requireNonNull(holder, "holder");
        Objects.requireNonNull(host, "host");
    }
}
