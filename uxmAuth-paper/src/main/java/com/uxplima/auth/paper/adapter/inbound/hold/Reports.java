package com.uxplima.auth.paper.adapter.inbound.hold;

import org.bukkit.entity.Player;

import com.uxplima.auth.domain.state.AuthMethod;

public interface Reports {

    Reports NONE = new Reports() {
        @Override
        public void loggedIn(Player player, AuthMethod method) {}

        @Override
        public void waiting(Player player) {}
    };

    void loggedIn(Player player, AuthMethod method);

    void waiting(Player player);
}
