package com.uxplima.auth.api.paper.event;

import java.util.Objects;
import java.util.UUID;

import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

import com.uxplima.auth.api.AccountType;

public final class KindSwitchEvent extends Event {

    private static final HandlerList HANDLERS = new HandlerList();

    private final UUID account;
    private final String name;
    private final AccountType to;

    public KindSwitchEvent(UUID account, String name, AccountType to) {
        super(true);
        this.account = Objects.requireNonNull(account, "account");
        this.name = Objects.requireNonNull(name, "name");
        this.to = Objects.requireNonNull(to, "to");
    }

    public UUID account() {
        return account;
    }

    public String name() {
        return name;
    }

    public AccountType to() {
        return to;
    }

    @Override
    public HandlerList getHandlers() {
        return HANDLERS;
    }

    public static HandlerList getHandlerList() {
        return HANDLERS;
    }
}
