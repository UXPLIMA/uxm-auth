package com.uxplima.auth.paper.adapter.outbound.hold;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Passes {

    private final Set<UUID> moving = ConcurrentHashMap.newKeySet();

    public void allow(UUID player) {
        moving.add(Objects.requireNonNull(player, "player"));
    }

    public void done(UUID player) {
        moving.remove(Objects.requireNonNull(player, "player"));
    }

    public boolean isPassing(UUID player) {
        return moving.contains(Objects.requireNonNull(player, "player"));
    }
}
