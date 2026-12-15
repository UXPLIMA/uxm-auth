package com.uxplima.auth.api.velocity.event;

import java.util.Objects;
import java.util.Optional;

import com.velocitypowered.api.proxy.Player;
import org.jspecify.annotations.Nullable;

public final class PreRegisterEvent {

    private final Player player;
    private volatile @Nullable String refusal;

    public PreRegisterEvent(Player player) {
        this.player = Objects.requireNonNull(player, "player");
    }

    public Player player() {
        return player;
    }

    public void refuse(String reason) {
        this.refusal = Objects.requireNonNull(reason, "reason");
    }

    public Optional<String> refusal() {
        return Optional.ofNullable(refusal);
    }
}
