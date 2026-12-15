package com.uxplima.auth.application.account;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.InactiveAccounts;
import org.jspecify.annotations.Nullable;

public final class PurgeInactive {

    public record Settings(boolean enabled, Duration after, boolean keepPremium, Duration every) {
        public Settings {
            Objects.requireNonNull(after, "after");
            Objects.requireNonNull(every, "every");
        }
    }

    public record Purged(int removed) {}

    private static final int BATCH = 500;

    private final InactiveAccounts inactive;
    private final AccountRepository accounts;
    private final Predicate<UUID> online;
    private final Supplier<Settings> settings;
    private final Clock clock;
    private final AtomicReference<@Nullable Instant> lastRun = new AtomicReference<>();

    public PurgeInactive(
            InactiveAccounts inactive,
            AccountRepository accounts,
            Predicate<UUID> online,
            Supplier<Settings> settings,
            Clock clock) {
        this.inactive = Objects.requireNonNull(inactive, "inactive");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.online = Objects.requireNonNull(online, "online");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Optional<Purged> tick() {
        Settings now = settings.get();
        Instant at = clock.instant();
        Instant last = lastRun.get();
        if (!now.enabled() || (last != null && at.isBefore(last.plus(now.every())))) {
            return Optional.empty();
        }
        lastRun.set(at);
        Instant before = at.minus(now.after());
        int removed = 0;
        UUID after = null;
        List<UUID> batch;
        do {
            batch = inactive.inactiveSince(before, now.keepPremium(), after, BATCH);
            for (UUID id : batch) {
                if (!online.test(id) && accounts.deleteIfInactive(id, before)) {
                    removed++;
                }
            }
            if (!batch.isEmpty()) {
                after = batch.getLast();
            }
        } while (batch.size() == BATCH);
        return Optional.of(new Purged(removed));
    }
}
