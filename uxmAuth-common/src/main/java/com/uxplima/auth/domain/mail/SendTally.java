package com.uxplima.auth.domain.mail;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;

import org.jspecify.annotations.Nullable;

public record SendTally(@Nullable Instant last, @Nullable Instant dayStart, int sent) {

    public static final Duration DAY = Duration.ofDays(1);

    public SendTally {
        if (sent < 0) {
            throw new IllegalArgumentException("A count of codes counts up from nothing, got " + sent);
        }
    }

    public static SendTally none() {
        return new SendTally(null, null, 0);
    }

    public Duration waitAt(Instant now, Duration cooldown, int perDay) {
        Objects.requireNonNull(now, "now");
        Objects.requireNonNull(cooldown, "cooldown");
        Duration wait = Duration.ZERO;
        if (last != null && last.plus(cooldown).isAfter(now)) {
            wait = Duration.between(now, last.plus(cooldown));
        }
        if (dayStart != null && sent >= perDay && dayStart.plus(DAY).isAfter(now)) {
            Duration day = Duration.between(now, dayStart.plus(DAY));
            wait = day.compareTo(wait) > 0 ? day : wait;
        }
        return wait;
    }

    public SendTally sentAt(Instant now) {
        Objects.requireNonNull(now, "now");
        if (dayStart == null || !now.isBefore(dayStart.plus(DAY))) {
            return new SendTally(now, now, 1);
        }
        return new SendTally(now, dayStart, sent + 1);
    }
}
