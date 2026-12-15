package com.uxplima.auth.paper.adapter.inbound.hold;

import org.bukkit.entity.Player;

import com.uxplima.auth.domain.state.AuthState;

@FunctionalInterface
public interface ScreenOffer {

    ScreenOffer NONE = (player, state) -> {};

    void offer(Player player, AuthState state);

    default void withdraw(Player player) {}
}
