package com.uxplima.auth.velocity.adapter;

import java.time.Instant;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.uxplima.auth.application.port.RememberedSessions;

public final class MemorySessions implements RememberedSessions {

    private final Set<UUID> held = new HashSet<>();

    public boolean holds(UUID account) {
        return held.contains(account);
    }

    public void hold(UUID account) {
        held.add(account);
    }

    @Override
    public void remember(UUID account, String address, String host, Instant until) {
        held.add(account);
    }

    @Override
    public boolean holds(UUID account, String address, String host, Instant now) {
        return held.contains(account);
    }

    @Override
    public void forget(UUID account) {
        held.remove(account);
    }

    @Override
    public Optional<Boolean> choice(UUID account) {
        return Optional.empty();
    }

    @Override
    public void choose(UUID account, boolean remember) {}
}
