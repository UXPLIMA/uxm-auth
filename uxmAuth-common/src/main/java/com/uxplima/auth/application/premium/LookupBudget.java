package com.uxplima.auth.application.premium;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.IntSupplier;

import com.uxplima.auth.domain.protection.AddressKey;

public final class LookupBudget {

    private static final Duration WINDOW = Duration.ofMinutes(10);

    private static final int SWEEP_PAST = 256;

    private static final Duration SWEEP_EVERY = Duration.ofSeconds(1);

    private final IntSupplier perAddress;
    private final Clock clock;
    private final Map<String, Deque<Instant>> spent = new HashMap<>();
    private Instant nextSweep = Instant.MIN;

    public LookupBudget(IntSupplier perAddress, Clock clock) {
        this.perAddress = Objects.requireNonNull(perAddress, "perAddress");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public static LookupBudget unlimited() {
        return new LookupBudget(() -> 0, Clock.systemUTC());
    }

    public synchronized boolean take(String address) {
        Objects.requireNonNull(address, "address");
        int cap = perAddress.getAsInt();
        if (cap <= 0) {
            return true;
        }
        Instant now = clock.instant();
        Instant oldest = now.minus(WINDOW);
        if (spent.size() > SWEEP_PAST && !now.isBefore(nextSweep)) {
            spent.values()
                    .removeIf(times -> times.isEmpty() || !times.peekLast().isAfter(oldest));
            nextSweep = now.plus(SWEEP_EVERY);
        }
        Deque<Instant> times = spent.computeIfAbsent(AddressKey.of(address), key -> new ArrayDeque<>());
        while (!times.isEmpty() && !times.peekFirst().isAfter(oldest)) {
            times.pollFirst();
        }
        if (times.size() >= cap) {
            return false;
        }
        times.addLast(now);
        return true;
    }
}
