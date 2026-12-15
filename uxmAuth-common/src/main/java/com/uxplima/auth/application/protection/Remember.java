package com.uxplima.auth.application.protection;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.regex.Pattern;

import com.uxplima.auth.application.port.RememberedSessions;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class Remember {

    private static final int LONGEST_HOST = 255;

    private static final Pattern PORT = Pattern.compile("[0-9]{1,5}");

    public enum Mode {
        OFF,
        EVERYONE,
        CHOSEN
    }

    public record Settings(Mode mode, Duration lasts) {
        public Settings {
            Objects.requireNonNull(mode, "mode");
            Objects.requireNonNull(lasts, "lasts");
        }
    }

    private final RememberedSessions store;
    private final Supplier<Settings> settings;
    private final Supplier<SharedAddresses> shared;
    private final Supplier<Instant> clock;
    private final Predicate<UUID> closed;

    public Remember(
            RememberedSessions store,
            Supplier<Settings> settings,
            Supplier<SharedAddresses> shared,
            Supplier<Instant> clock) {
        this(store, settings, shared, clock, account -> false);
    }

    public Remember(
            RememberedSessions store,
            Supplier<Settings> settings,
            Supplier<SharedAddresses> shared,
            Supplier<Instant> clock,
            Predicate<UUID> closed) {
        this.store = Objects.requireNonNull(store, "store");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.shared = Objects.requireNonNull(shared, "shared");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.closed = Objects.requireNonNull(closed, "closed");
    }

    public void loggedIn(UUID account, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(address, "address");
        Settings now = settings.get();
        boolean wanted =
                switch (now.mode()) {
                    case OFF -> false;
                    case EVERYONE -> true;
                    case CHOSEN -> store.choice(account).orElse(false);
                };
        if (wanted && !shared.get().through(address, Objects.requireNonNull(host, "host"))) {
            store.remember(account, address, typed(host), clock.get().plus(now.lasts()));
            if (now.mode() == Mode.CHOSEN && !chose(account)) {
                store.forget(account);
            }
        }
    }

    public boolean resumes(UUID account, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(address, "address");
        if (settings.get().mode() == Mode.OFF || shared.get().through(address, Objects.requireNonNull(host, "host"))) {
            return false;
        }
        return store.holds(account, address, typed(host), clock.get()) && !closed.test(account);
    }

    static String typed(String host) {
        String name = host;
        int marker = name.indexOf('\0');
        if (marker >= 0) {
            name = name.substring(0, marker);
        }
        name = name.strip().toLowerCase(Locale.ROOT);
        int colon = name.indexOf(':');
        if (colon >= 0
                && colon == name.lastIndexOf(':')
                && PORT.matcher(name.substring(colon + 1)).matches()) {
            name = name.substring(0, colon);
        }
        while (name.endsWith(".")) {
            name = name.substring(0, name.length() - 1);
        }
        return name.length() > LONGEST_HOST ? name.substring(0, LONGEST_HOST) : name;
    }

    public void choose(UUID account, boolean remember) {
        store.choose(Objects.requireNonNull(account, "account"), remember);
        if (!remember) {
            store.forget(account);
        }
    }

    public boolean chose(UUID account) {
        return store.choice(Objects.requireNonNull(account, "account")).orElse(false);
    }

    public void forget(UUID account) {
        store.forget(Objects.requireNonNull(account, "account"));
    }
}
