package com.uxplima.auth.application.premium;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Objects;
import java.util.function.IntSupplier;

public final class RequestCap {

    private static final Duration WINDOW = Duration.ofMinutes(10);

    private final IntSupplier cap;
    private final Clock clock;
    private final Deque<Instant> sent = new ArrayDeque<>();

    public RequestCap(IntSupplier cap, Clock clock) {
        this.cap = Objects.requireNonNull(cap, "cap");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public synchronized boolean take() {
        Instant now = clock.instant();
        Instant oldest = now.minus(WINDOW);
        while (!sent.isEmpty() && !sent.peekFirst().isAfter(oldest)) {
            sent.pollFirst();
        }
        if (sent.size() >= cap.getAsInt()) {
            return false;
        }
        sent.addLast(now);
        return true;
    }
}
