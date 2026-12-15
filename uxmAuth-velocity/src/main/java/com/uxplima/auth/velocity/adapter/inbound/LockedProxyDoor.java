package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Objects;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

import com.uxplima.auth.application.message.Keys;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;

public final class LockedProxyDoor {

    private final Component reason;

    public LockedProxyDoor() {
        this(defaultReason());
    }

    public LockedProxyDoor(Component reason) {
        this.reason = Objects.requireNonNull(reason, "reason");
    }

    public static Component defaultReason() {
        return MiniMessage.miniMessage().deserialize(Keys.START_FAILED_KICK.defaultTemplate());
    }

    @Subscribe(priority = Short.MAX_VALUE)
    public void onPreLogin(PreLoginEvent event) {
        event.setResult(PreLoginEvent.PreLoginComponentResult.denied(reason));
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void onPreLoginAgain(PreLoginEvent event) {
        event.setResult(PreLoginEvent.PreLoginComponentResult.denied(reason));
    }

    @Subscribe(priority = Short.MIN_VALUE)
    public void onLogin(LoginEvent event) {
        event.setResult(ResultedEvent.ComponentResult.denied(reason));
    }
}
