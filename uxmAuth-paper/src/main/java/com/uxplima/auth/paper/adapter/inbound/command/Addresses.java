package com.uxplima.auth.paper.adapter.inbound.command;

import java.net.InetSocketAddress;

import org.bukkit.entity.Player;

public final class Addresses {

    static final String UNKNOWN = "unknown";

    private Addresses() {}

    public static String of(Player player) {
        InetSocketAddress address = player.getAddress();
        return address == null || address.getAddress() == null
                ? UNKNOWN
                : address.getAddress().getHostAddress();
    }
}
