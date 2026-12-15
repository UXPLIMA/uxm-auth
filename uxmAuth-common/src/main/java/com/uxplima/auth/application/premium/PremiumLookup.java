package com.uxplima.auth.application.premium;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.uxplima.auth.application.perf.Timings;
import com.uxplima.auth.application.port.NameSource;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.PremiumAnswer;

public final class PremiumLookup {

    private static final int SWEEP_PAST = 256;

    private record Kept(PremiumAnswer answer, Instant until) {}

    private final Supplier<List<NameSource>> sources;
    private final Supplier<Duration> keepFor;
    private final Clock clock;
    private final Timings timings;
    private final Map<String, Kept> kept = new ConcurrentHashMap<>();

    public PremiumLookup(Supplier<List<NameSource>> sources, Supplier<Duration> keepFor, Clock clock) {
        this(sources, keepFor, clock, new Timings(System::nanoTime));
    }

    public PremiumLookup(Supplier<List<NameSource>> sources, Supplier<Duration> keepFor, Clock clock, Timings timings) {
        this.sources = Objects.requireNonNull(sources, "sources");
        this.keepFor = Objects.requireNonNull(keepFor, "keepFor");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.timings = Objects.requireNonNull(timings, "timings");
    }

    public Optional<PremiumAnswer> known(PlayerName name) {
        Objects.requireNonNull(name, "name");
        Kept known = kept.get(name.key());
        return known != null && clock.instant().isBefore(known.until())
                ? Optional.of(known.answer())
                : Optional.empty();
    }

    public PremiumAnswer lookup(PlayerName name) {
        Objects.requireNonNull(name, "name");
        Instant now = clock.instant();
        Kept known = kept.get(name.key());
        if (known != null && now.isBefore(known.until())) {
            return known.answer();
        }
        PremiumAnswer answer = ask(name);
        if (!(answer instanceof PremiumAnswer.Unknown)) {
            keep(name, answer, now);
        }
        return answer;
    }

    private PremiumAnswer ask(PlayerName name) {
        for (NameSource source : sources.get()) {
            long start = timings.start();
            PremiumAnswer answer;
            try {
                answer = source.ask(name);
            } finally {
                timings.stop(Timings.Kind.MOJANG, start);
            }
            if (!(answer instanceof PremiumAnswer.Unknown)) {
                return answer;
            }
        }
        return new PremiumAnswer.Unknown();
    }

    private void keep(PlayerName name, PremiumAnswer answer, Instant now) {
        kept.put(name.key(), new Kept(answer, now.plus(keepFor.get())));
        if (kept.size() > SWEEP_PAST) {
            kept.values().removeIf(old -> !now.isBefore(old.until()));
        }
    }

    int kept() {
        return kept.size();
    }
}
