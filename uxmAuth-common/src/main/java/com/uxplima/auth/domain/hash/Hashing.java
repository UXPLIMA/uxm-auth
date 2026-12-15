package com.uxplima.auth.domain.hash;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.LongConsumer;
import java.util.function.LongSupplier;

import com.uxplima.auth.domain.password.Password;

public final class Hashing {

    private final PasswordHasher current;
    private final Map<HashAlgorithm, PasswordHasher> readers = new EnumMap<>(HashAlgorithm.class);

    public Hashing(PasswordHasher current, List<PasswordHasher> all) {
        this.current = Objects.requireNonNull(current, "current");
        Objects.requireNonNull(all, "all");
        for (PasswordHasher hasher : all) {
            readers.put(hasher.algorithm(), hasher);
        }
        readers.put(current.algorithm(), current);
    }

    public Hashing observed(LongSupplier ticks, LongConsumer spent) {
        Objects.requireNonNull(ticks, "ticks");
        Objects.requireNonNull(spent, "spent");
        return new Hashing(
                new Timed(current, ticks, spent),
                readers.values().stream()
                        .filter(reader -> reader != current)
                        .<PasswordHasher>map(reader -> new Timed(reader, ticks, spent))
                        .toList());
    }

    private record Timed(PasswordHasher hasher, LongSupplier ticks, LongConsumer spent) implements PasswordHasher {
        @Override
        public HashAlgorithm algorithm() {
            return hasher.algorithm();
        }

        @Override
        public PasswordHash hash(Password password) {
            long start = ticks.getAsLong();
            try {
                return hasher.hash(password);
            } finally {
                spent.accept(ticks.getAsLong() - start);
            }
        }

        @Override
        public boolean verify(Password password, PasswordHash hash) {
            long start = ticks.getAsLong();
            try {
                return hasher.verify(password, hash);
            } finally {
                spent.accept(ticks.getAsLong() - start);
            }
        }

        @Override
        public boolean isCurrent(PasswordHash hash) {
            return hasher.isCurrent(hash);
        }
    }

    public HashAlgorithm currentAlgorithm() {
        return current.algorithm();
    }

    public PasswordHash hash(Password password) {
        return current.hash(Objects.requireNonNull(password, "password"));
    }

    public Verification verify(Password password, PasswordHash stored) {
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(stored, "stored");
        Optional<PasswordHasher> reader = HashFormats.recognise(stored).map(readers::get);
        if (reader.isEmpty() || !reader.get().verify(password, stored)) {
            return new Verification.Wrong();
        }
        if (reader.get() == current && current.isCurrent(stored)) {
            return new Verification.Right();
        }
        return new Verification.RightButRehash(current.hash(password));
    }
}
