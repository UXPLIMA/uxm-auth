package com.uxplima.auth.api.velocity.event;

import java.util.Objects;
import java.util.UUID;

import com.velocitypowered.api.proxy.Player;

public final class VouchEvent {

    private final Player player;
    private final UUID account;
    private final String name;
    private volatile boolean vouched;

    public VouchEvent(Player player, UUID account, String name) {
        this.player = Objects.requireNonNull(player, "player");
        this.account = Objects.requireNonNull(account, "account");
        this.name = Objects.requireNonNull(name, "name");
    }

    public Player player() {
        return player;
    }

    public UUID account() {
        return account;
    }

    public String name() {
        return name;
    }

    public void vouch() {
        this.vouched = true;
    }

    public boolean vouched() {
        return vouched;
    }
}
