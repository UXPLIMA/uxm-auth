package com.uxplima.auth.api.paper.event;

import java.util.Objects;
import java.util.UUID;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

public final class PasswordChangeEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID account;
    private final String name;

    public PasswordChangeEvent(UUID account, String name) {
        super(true);
        this.account = Objects.requireNonNull(account, "account");
        this.name = Objects.requireNonNull(name, "name");
    }

    public UUID account() {
        return account;
    }

    public String name() {
        return name;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
