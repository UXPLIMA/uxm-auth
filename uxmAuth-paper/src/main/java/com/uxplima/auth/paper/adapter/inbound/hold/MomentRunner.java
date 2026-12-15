package com.uxplima.auth.paper.adapter.inbound.hold;

import org.bukkit.entity.Player;

import com.uxplima.auth.adapter.outbound.AuthSettings;

@FunctionalInterface
public interface MomentRunner {

    void fire(Player player, AuthSettings.Moment moment);
}
