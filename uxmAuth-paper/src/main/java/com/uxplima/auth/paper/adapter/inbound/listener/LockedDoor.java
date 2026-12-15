package com.uxplima.auth.paper.adapter.inbound.listener;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;

import com.uxplima.auth.application.message.Keys;

public final class LockedDoor implements Listener {

    private static final String PLAIN =
            "This server's login could not start, so nobody can join until its staff fix it. Try again later.";

    private final Component reason = reason();

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLoginAgain(AsyncPlayerPreLoginEvent event) {
        event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, reason);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        event.getPlayer().kick(reason);
    }

    public static Component reason() {
        try {
            return MiniMessage.miniMessage().deserialize(Keys.START_FAILED_KICK.defaultTemplate());
        } catch (RuntimeException | LinkageError unreadable) {
            return Component.text(PLAIN);
        }
    }
}
