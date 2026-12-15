package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.logging.Logger;

import net.kyori.adventure.audience.Audience;

public final class UnansweredPresses {

    public enum Dropped {
        NOT_WAITING,
        OTHER_CONNECTION
    }

    private final ScreenShower shower;
    private final Logger logger;

    public UnansweredPresses(ScreenShower shower, Logger logger) {
        this.shower = Objects.requireNonNull(shower, "shower");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public void dropped(Audience who, String name, OptionalLong opening, Dropped why) {
        Objects.requireNonNull(who, "who");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(opening, "opening");
        Objects.requireNonNull(why, "why");
        logger.info(() -> "A screen press from " + name + " was not run (" + why + ", opening " + describe(opening)
                + "); the screen is closed.");
        shower.close(who);
    }

    public void gone(Audience who, String name, OptionalLong opening, DialogSpec screen) {
        Objects.requireNonNull(who, "who");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(opening, "opening");
        Objects.requireNonNull(screen, "screen");
        logger.info(() -> "A login from " + name + " found its session gone or opened again (opening "
                + describe(opening) + "); the login screen is shown again.");
        shower.show(who, screen);
    }

    public static Optional<Dropped> dropFor(boolean waiting, boolean sameConnection) {
        if (!waiting) {
            return Optional.of(Dropped.NOT_WAITING);
        }
        return sameConnection ? Optional.empty() : Optional.of(Dropped.OTHER_CONNECTION);
    }

    private static String describe(OptionalLong opening) {
        return opening.isPresent() ? String.valueOf(opening.getAsLong()) : "none";
    }
}
