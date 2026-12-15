package com.uxplima.auth.domain.premium;

import java.util.Objects;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.uxplima.auth.domain.name.PlayerName;

public final class MarkedName {

    public static final int LONGEST = 16;

    private static final Pattern PAPER_NAME = Pattern.compile("[A-Za-z0-9_]+");

    private static final int TRIES = 10_000;

    private MarkedName() {}

    public static PlayerName freeFor(PlayerName name, String mark, Predicate<PlayerName> taken) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(mark, "mark");
        Objects.requireNonNull(taken, "taken");
        if (mark.isEmpty() || mark.length() > LONGEST - 3) {
            throw new IllegalArgumentException(
                    "the mark must be from 1 to " + (LONGEST - 3) + " characters, got: \"" + mark + "\"");
        }
        for (int number = 1; number <= TRIES; number++) {
            String suffix = number == 1 ? mark : mark + number;
            String base = name.value().substring(0, Math.min(name.value().length(), LONGEST - suffix.length()));
            PlayerName candidate = new PlayerName(base + suffix);
            if (!taken.test(candidate)) {
                return candidate;
            }
        }
        throw new IllegalStateException("no free name is left for " + name.value() + " with the mark " + mark);
    }

    public static boolean paperAccepts(String mark) {
        return PAPER_NAME.matcher(Objects.requireNonNull(mark, "mark")).matches();
    }
}
