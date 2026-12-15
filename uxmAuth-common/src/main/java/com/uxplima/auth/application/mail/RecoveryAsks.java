package com.uxplima.auth.application.mail;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.uxplima.auth.domain.protection.AddressKey;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class RecoveryAsks {

    static final Duration HOUR = Duration.ofHours(1);

    private static final long SWEEP_EVERY = 1024;

    private record Window(Instant start, int asks) {}

    private final Map<String, Window> windows = new ConcurrentHashMap<>();
    private final AtomicLong asked = new AtomicLong();
    private final IntSupplier perHour;
    private final Supplier<SharedAddresses> shared;
    private final Supplier<Instant> clock;

    public RecoveryAsks(IntSupplier perHour, Supplier<SharedAddresses> shared, Supplier<Instant> clock) {
        this.perHour = Objects.requireNonNull(perHour, "perHour");
        this.shared = Objects.requireNonNull(shared, "shared");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static RecoveryAsks unlimited() {
        return new RecoveryAsks(() -> Integer.MAX_VALUE, SharedAddresses::none, Instant::now);
    }

    public Optional<Duration> ask(String address, String host) {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        if (!AddressKey.isAddress(address) || shared.get().through(address, host)) {
            return Optional.empty();
        }
        if (asked.incrementAndGet() % SWEEP_EVERY == 0) {
            sweep();
        }
        Instant now = clock.get();
        int most = perHour.getAsInt();
        AtomicReference<Duration> wait = new AtomicReference<>(Duration.ZERO);
        windows.compute(AddressKey.of(address), (key, before) -> {
            if (before == null || !now.isBefore(before.start().plus(HOUR))) {
                return new Window(now, 1);
            }
            if (before.asks() >= most) {
                wait.set(Duration.between(now, before.start().plus(HOUR)));
                return before;
            }
            return new Window(before.start(), before.asks() + 1);
        });
        Duration left = Objects.requireNonNull(wait.get(), "wait");
        return left.isZero() ? Optional.empty() : Optional.of(left);
    }

    private void sweep() {
        Instant now = clock.get();
        for (String key : List.copyOf(windows.keySet())) {
            windows.computeIfPresent(
                    key, (address, kept) -> now.isBefore(kept.start().plus(HOUR)) ? kept : null);
        }
    }

    public boolean shared(String address, String host) {
        return shared.get().through(address, host);
    }
}
