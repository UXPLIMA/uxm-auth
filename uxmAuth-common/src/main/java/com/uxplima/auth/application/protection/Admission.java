package com.uxplima.auth.application.protection;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class Admission {

    public record Arrival(String address, String host) {
        public Arrival {
            Objects.requireNonNull(address, "address");
            Objects.requireNonNull(host, "host");
        }
    }

    public record Refused(Keys key, Map<String, String> values, Duration lasts) {
        public Refused {
            Objects.requireNonNull(key, "key");
            values = Map.copyOf(Objects.requireNonNull(values, "values"));
            Objects.requireNonNull(lasts, "lasts");
        }

        public Refused(Keys key, Map<String, String> values) {
            this(key, values, Duration.ZERO);
        }
    }

    public interface Rule {
        Optional<Refused> check(Arrival arrival);
    }

    private final Supplier<SharedAddresses> shared;
    private final List<Rule> rules;

    public Admission(Supplier<SharedAddresses> shared, List<Rule> rules) {
        this.shared = Objects.requireNonNull(shared, "shared");
        this.rules = List.copyOf(Objects.requireNonNull(rules, "rules"));
    }

    public static Admission none() {
        return new Admission(SharedAddresses::none, List.of());
    }

    public Optional<Refused> decide(Arrival arrival) {
        Objects.requireNonNull(arrival, "arrival");
        if (shared.get().through(arrival.address(), arrival.host())) {
            return Optional.empty();
        }
        for (Rule rule : rules) {
            Optional<Refused> refused = rule.check(arrival);
            if (refused.isPresent()) {
                return refused;
            }
        }
        return Optional.empty();
    }
}
