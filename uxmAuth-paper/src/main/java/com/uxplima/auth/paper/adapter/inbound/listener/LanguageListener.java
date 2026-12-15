package com.uxplima.auth.paper.adapter.inbound.listener;

import java.util.Objects;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLocaleChangeEvent;

import com.uxplima.uxmlib.text.language.LanguageResolver;

public final class LanguageListener implements Listener {

    private final LanguageResolver resolver;

    public LanguageListener(LanguageResolver resolver) {
        this.resolver = Objects.requireNonNull(resolver, "resolver");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onJoin(PlayerJoinEvent event) {
        resolver.settle(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onLocaleChange(PlayerLocaleChangeEvent event) {
        resolver.rememberClient(event.getPlayer().getUniqueId(), event.locale());
    }
}
