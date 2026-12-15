package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

@FunctionalInterface
public interface InactiveAccounts {

    List<UUID> inactiveSince(Instant before, boolean keepPremium, @Nullable UUID after, int limit);
}
