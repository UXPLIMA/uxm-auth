package com.uxplima.auth.velocity.adapter.inbound;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

public final class Waiters {

    private record Held(UUID id, String name, Instant until) {}

    private final Map<InetSocketAddress, Held> held = new HashMap<>();
    private final Clock clock;
    private final Supplier<Duration> keep;

    public Waiters(Clock clock, Supplier<Duration> keep) {
        this.clock = Objects.requireNonNull(clock, "clock");
        this.keep = Objects.requireNonNull(keep, "keep");
    }

    public synchronized boolean hold(InetSocketAddress connection, UUID id, String name) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(id, "id");
        String lower = Objects.requireNonNull(name, "name").toLowerCase(Locale.ROOT);
        Instant now = clock.instant();
        held.values().removeIf(each -> each.until().isBefore(now));
        for (Map.Entry<InetSocketAddress, Held> each : held.entrySet()) {
            if (!each.getKey().equals(connection)
                    && (each.getValue().id().equals(id)
                            || each.getValue().name().equals(lower))) {
                return false;
            }
        }
        held.put(connection, new Held(id, lower, now.plus(keep.get())));
        return true;
    }

    public synchronized boolean heldByAnother(InetSocketAddress connection, UUID id) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(id, "id");
        Instant now = clock.instant();
        return held.entrySet().stream()
                .anyMatch(each -> !each.getKey().equals(connection)
                        && each.getValue().id().equals(id)
                        && !each.getValue().until().isBefore(now));
    }

    public synchronized Optional<UUID> release(InetSocketAddress connection) {
        return Optional.ofNullable(held.remove(Objects.requireNonNull(connection, "connection")))
                .map(Held::id);
    }
}
