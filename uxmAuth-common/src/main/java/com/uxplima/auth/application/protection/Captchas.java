package com.uxplima.auth.application.protection;

import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.protection.CaptchaPicture;
import org.jspecify.annotations.Nullable;

public final class Captchas implements LogIn.Captcha {

    private static final long SWEEP_EVERY = 1024;

    public enum When {
        OFF,
        REGISTER,
        FAILURES,
        BOTH;

        boolean atRegistration() {
            return this == REGISTER || this == BOTH;
        }

        boolean afterFailures() {
            return this == FAILURES || this == BOTH;
        }
    }

    public enum JavaScreen {
        DIALOG,
        MAP
    }

    public record Settings(
            When when, int afterFailures, int length, String characters, Duration failureMemory, JavaScreen java) {
        public Settings {
            Objects.requireNonNull(when, "when");
            Objects.requireNonNull(characters, "characters");
            Objects.requireNonNull(failureMemory, "failureMemory");
            Objects.requireNonNull(java, "java");
            if (afterFailures < 1) {
                throw new IllegalArgumentException("captcha.after-failures must be at least 1, got " + afterFailures);
            }
            if (length < 3 || length > CaptchaPicture.LONGEST) {
                throw new IllegalArgumentException("captcha.length must be 3 to " + CaptchaPicture.LONGEST
                        + ", the most a map shows legibly; got " + length);
            }
            if (characters.isEmpty() || !CaptchaPicture.drawable(characters)) {
                throw new IllegalArgumentException(
                        "captcha.characters must be capital letters A to Z and digits 0 to 9, got: " + characters);
            }
            if (failureMemory.isNegative() || failureMemory.isZero()) {
                throw new IllegalArgumentException("captcha.failure-memory-minutes must be at least 1");
            }
        }
    }

    private record Showing(@Nullable String code, boolean solved) {}

    private record Tally(int count, Instant last) {}

    private final Map<UUID, Showing> showings = new ConcurrentHashMap<>();
    private final Map<String, Tally> tallies = new ConcurrentHashMap<>();
    private final AtomicLong failures = new AtomicLong();
    private final Supplier<Settings> settings;
    private final RandomGenerator random;
    private final Supplier<Instant> clock;

    public static Captchas off() {
        Settings off =
                new Settings(When.OFF, 3, 5, "ABCDEFGHJKMNPQRSTUVWXYZ23456789", Duration.ofHours(1), JavaScreen.DIALOG);
        return new Captchas(() -> off, new SecureRandom(), Instant::now);
    }

    public Captchas(Supplier<Settings> settings, RandomGenerator random, Supplier<Instant> clock) {
        this.settings = Objects.requireNonNull(settings, "settings");
        this.random = Objects.requireNonNull(random, "random");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean blocksRegistration(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        return settings.get().when().atRegistration() && !solved(connection);
    }

    @Override
    public boolean blocks(UUID connection, PlayerName name) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(name, "name");
        Settings now = settings.get();
        if (!now.when().afterFailures() || solved(connection)) {
            return false;
        }
        Tally tally = tallies.get(key(name));
        return tally != null && fresh(tally, now) && tally.count() >= now.afterFailures();
    }

    @Override
    public void failed(PlayerName name) {
        Objects.requireNonNull(name, "name");
        if (failures.incrementAndGet() % SWEEP_EVERY == 0) {
            sweep();
        }
        Settings now = settings.get();
        Instant at = clock.get();
        tallies.compute(
                key(name),
                (key, before) ->
                        before == null || !fresh(before, now) ? new Tally(1, at) : new Tally(before.count() + 1, at));
    }

    @Override
    public void passed(PlayerName name) {
        tallies.compute(key(Objects.requireNonNull(name, "name")), (key, before) -> null);
    }

    public String show(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        Settings now = settings.get();
        StringBuilder code = new StringBuilder(now.length());
        for (int i = 0; i < now.length(); i++) {
            code.append(now.characters().charAt(random.nextInt(now.characters().length())));
        }
        String drawn = code.toString();
        showings.compute(connection, (id, before) -> new Showing(drawn, before != null && before.solved()));
        return drawn;
    }

    public CaptchaPicture showPicture(UUID connection) {
        return CaptchaPicture.draw(show(connection), random);
    }

    public Optional<String> code(UUID connection) {
        Showing showing = showings.get(Objects.requireNonNull(connection, "connection"));
        return showing == null ? Optional.empty() : Optional.ofNullable(showing.code());
    }

    public boolean solve(UUID connection, String typed) {
        Objects.requireNonNull(connection, "connection");
        String answer = Objects.requireNonNull(typed, "typed").strip().toUpperCase(Locale.ROOT);
        AtomicBoolean right = new AtomicBoolean();
        showings.computeIfPresent(connection, (id, showing) -> {
            right.set(showing.code() != null && showing.code().equals(answer));
            return new Showing(null, showing.solved() || right.get());
        });
        return right.get();
    }

    public void forget(UUID connection) {
        showings.compute(Objects.requireNonNull(connection, "connection"), (id, before) -> null);
    }

    int kept() {
        return tallies.size();
    }

    private boolean solved(UUID connection) {
        Showing showing = showings.get(connection);
        return showing != null && showing.solved();
    }

    private boolean fresh(Tally tally, Settings now) {
        return tally.last().plus(now.failureMemory()).isAfter(clock.get());
    }

    private void sweep() {
        Settings now = settings.get();
        for (String key : List.copyOf(tallies.keySet())) {
            tallies.computeIfPresent(key, (name, kept) -> fresh(kept, now) ? kept : null);
        }
    }

    private static String key(PlayerName name) {
        return name.value().toLowerCase(Locale.ROOT);
    }
}
