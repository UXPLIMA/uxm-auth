package com.uxplima.auth.adapter.outbound;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.uxplima.uxmlib.storage.StorageException;

public final class TableUpkeep implements Runnable {

    private final SqlAddressTallies addresses;
    private final SqlRememberedSessions sessions;
    private final Supplier<Duration> forgiveAfter;
    private final Clock clock;
    private final Consumer<String> console;

    public TableUpkeep(
            SqlAddressTallies addresses,
            SqlRememberedSessions sessions,
            Supplier<Duration> forgiveAfter,
            Clock clock,
            Consumer<String> console) {
        this.addresses = Objects.requireNonNull(addresses, "addresses");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.forgiveAfter = Objects.requireNonNull(forgiveAfter, "forgiveAfter");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.console = Objects.requireNonNull(console, "console");
    }

    @Override
    public void run() {
        Instant now = clock.instant();
        try {
            addresses.forgetQuietSince(now.minus(forgiveAfter.get()));
            sessions.dropExpired(now);
        } catch (StorageException failed) {
            console.accept("Could not clear forgiven addresses and ended sessions; the next day tries again: "
                    + failed.getMessage());
        }
    }
}
