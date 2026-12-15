package com.uxplima.auth.api.velocity.event;

import java.util.Objects;

import com.velocitypowered.api.proxy.Player;

public record FailedLoginEvent(Player player, int attemptsLeft) {
    public FailedLoginEvent {
        Objects.requireNonNull(player, "player");
    }
}
