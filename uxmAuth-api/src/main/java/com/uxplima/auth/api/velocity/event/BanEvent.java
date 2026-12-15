package com.uxplima.auth.api.velocity.event;

import java.time.Duration;
import java.util.Objects;

public record BanEvent(String address, Duration length) {
    public BanEvent {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(length, "length");
    }
}
