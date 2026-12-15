package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.uxplima.auth.adapter.outbound.AuthSettings;

public final class Welcomes {

    private final Map<UUID, AuthSettings.Moment> waiting = new ConcurrentHashMap<>();

    public void keep(UUID connection, AuthSettings.Moment moment) {
        waiting.put(Objects.requireNonNull(connection, "connection"), Objects.requireNonNull(moment, "moment"));
    }

    public Optional<AuthSettings.Moment> take(UUID connection) {
        return Optional.ofNullable(waiting.remove(Objects.requireNonNull(connection, "connection")));
    }

    public void forget(UUID connection) {
        waiting.remove(Objects.requireNonNull(connection, "connection"));
    }
}
