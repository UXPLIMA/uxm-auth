package com.uxplima.auth.paper.adapter.outbound.client;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;

public final class ProxyClients implements Predicate<UUID> {

    static final int MOST = 10_000;

    private final Map<UUID, Boolean> withoutDialogs = new LinkedHashMap<>();

    public synchronized void told(UUID id, boolean dialogs) {
        Objects.requireNonNull(id, "id");
        withoutDialogs.remove(id);
        if (dialogs) {
            return;
        }
        withoutDialogs.put(id, Boolean.TRUE);
        if (withoutDialogs.size() > MOST) {
            withoutDialogs.remove(withoutDialogs.keySet().iterator().next());
        }
    }

    @Override
    public synchronized boolean test(UUID id) {
        return !withoutDialogs.containsKey(Objects.requireNonNull(id, "id"));
    }
}
