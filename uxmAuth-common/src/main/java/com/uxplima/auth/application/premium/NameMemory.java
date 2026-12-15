package com.uxplima.auth.application.premium;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.uxplima.auth.domain.name.PlayerName;

public final class NameMemory {

    private static final int SWEEP_PAST = 256;

    private final Supplier<Duration> keepFor;
    private final Clock clock;
    private final Map<String, Instant> until = new ConcurrentHashMap<>();

    public NameMemory(Supplier<Duration> keepFor, Clock clock) {
        this.keepFor = Objects.requireNonNull(keepFor, "keepFor");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public void remember(String address, PlayerName name) {
        Instant now = clock.instant();
        until.put(key(address, name), now.plus(keepFor.get()));
        if (until.size() > SWEEP_PAST) {
            until.values().removeIf(end -> !now.isBefore(end));
        }
    }

    public boolean holds(String address, PlayerName name) {
        Instant end = until.get(key(address, name));
        return end != null && clock.instant().isBefore(end);
    }

    public void forget(String address, PlayerName name) {
        until.remove(key(address, name));
    }

    private static String key(String address, PlayerName name) {
        return Objects.requireNonNull(address, "address") + "/"
                + Objects.requireNonNull(name, "name").key();
    }

    int remembered() {
        return until.size();
    }
}
