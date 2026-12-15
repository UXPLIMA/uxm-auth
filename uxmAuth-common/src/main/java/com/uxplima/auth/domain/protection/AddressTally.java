package com.uxplima.auth.domain.protection;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

public record AddressTally(
        int failures,
        int step,
        @Nullable Instant bannedUntil,
        @Nullable Instant lastFailure) {

    public AddressTally {
        if (failures < 0 || step < 0) {
            throw new IllegalArgumentException("A tally counts up from nothing");
        }
    }

    public static AddressTally clean() {
        return new AddressTally(0, 0, null, null);
    }

    public boolean bannedAt(Instant now) {
        return bannedUntil != null && Objects.requireNonNull(now, "now").isBefore(bannedUntil);
    }

    public Duration leftAt(Instant now) {
        return bannedAt(now) ? Duration.between(now, bannedUntil) : Duration.ZERO;
    }

    public AddressTally failedAt(Instant now, BanSteps steps) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(steps, "steps");
        AddressTally from = forgivenAt(now, steps) ? clean() : this;
        int counted = from.failures + 1;
        if (counted < steps.failures()) {
            return new AddressTally(counted, from.step, from.bannedUntil, now);
        }
        return new AddressTally(0, steps.next(from.step), now.plus(steps.length(from.step)), now);
    }

    private boolean forgivenAt(Instant now, BanSteps steps) {
        Instant quietSince = lastFailure;
        if (bannedUntil != null && (quietSince == null || bannedUntil.isAfter(quietSince))) {
            quietSince = bannedUntil;
        }
        return quietSince != null && !now.isBefore(quietSince.plus(steps.forgiveAfter()));
    }
}
