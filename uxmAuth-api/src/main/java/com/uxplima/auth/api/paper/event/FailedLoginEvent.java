package com.uxplima.auth.api.paper.event;

import java.util.Objects;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

public final class FailedLoginEvent extends PlayerEvent {

    private static final HandlerList HANDLERS = new HandlerList();

    private final int attemptsLeft;

    public FailedLoginEvent(Player player, int attemptsLeft) {
        super(Objects.requireNonNull(player, "player"), true);
        this.attemptsLeft = attemptsLeft;
    }

    public int attemptsLeft() {
        return attemptsLeft;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
