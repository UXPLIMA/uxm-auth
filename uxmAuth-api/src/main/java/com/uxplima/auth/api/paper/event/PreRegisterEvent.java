package com.uxplima.auth.api.paper.event;

import java.util.Objects;
import java.util.Optional;

import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.player.PlayerEvent;

import org.jspecify.annotations.Nullable;

public final class PreRegisterEvent extends PlayerEvent implements Cancellable {

    private static final HandlerList HANDLERS = new HandlerList();

    private @Nullable String refusal;

    public PreRegisterEvent(Player player) {
        super(Objects.requireNonNull(player, "player"), true);
    }

    public void refuse(String reason) {
        this.refusal = Objects.requireNonNull(reason, "reason");
    }

    public Optional<String> refusal() {
        return Optional.ofNullable(refusal);
    }

    @Override
    public boolean isCancelled() {
        return refusal != null;
    }

    @Override
    public void setCancelled(boolean cancel) {
        refusal = cancel ? Objects.requireNonNullElse(refusal, "") : null;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
