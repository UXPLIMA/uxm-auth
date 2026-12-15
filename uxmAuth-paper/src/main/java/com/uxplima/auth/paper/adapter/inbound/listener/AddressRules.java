package com.uxplima.auth.paper.adapter.inbound.listener;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

import com.uxplima.auth.application.protection.Admission;

public final class AddressRules {

    private record Kept(Optional<Admission.Refused> refused, Instant at) {}

    private static final Duration KEEP = Duration.ofMinutes(1);

    private static final int SWEEP_PAST = 256;

    private final Admission admission;
    private final Clock clock;
    private final Map<InetSocketAddress, Kept> kept = new ConcurrentHashMap<>();
    private final AtomicReference<Instant> nextSweep = new AtomicReference<>(Instant.MIN);

    public AddressRules(Admission admission, Clock clock) {
        this.admission = Objects.requireNonNull(admission, "admission");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Optional<Admission.Refused> atHello(InetSocketAddress connection, String host) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(host, "host");
        Optional<Admission.Refused> refused =
                admission.decide(new Admission.Arrival(connection.getAddress().getHostAddress(), host));
        Instant now = clock.instant();
        kept.put(connection, new Kept(refused, now));
        Instant due = nextSweep.get();
        if (kept.size() > SWEEP_PAST && !now.isBefore(due) && nextSweep.compareAndSet(due, now.plusSeconds(1))) {
            kept.values().removeIf(old -> old.at().isBefore(now.minus(KEEP)));
        }
        return refused;
    }

    public Optional<Admission.Refused> atPreLogin(InetSocketAddress connection, Admission.Arrival arrival) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(arrival, "arrival");
        Kept atHello = kept.remove(connection);
        if (atHello != null && !atHello.at().isBefore(clock.instant().minus(KEEP))) {
            return atHello.refused();
        }
        return admission.decide(arrival);
    }
}
