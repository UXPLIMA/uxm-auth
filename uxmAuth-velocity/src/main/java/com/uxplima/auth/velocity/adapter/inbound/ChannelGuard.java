package com.uxplima.auth.velocity.adapter.inbound;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.uxmlib.text.message.Messages;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.player.PlayerChannelUnregisterEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.messages.ChannelIdentifier;

public final class ChannelGuard {

    private static final short EARLY = 1000;

    private static final Set<String> REGISTERING =
            Set.of("minecraft:register", "minecraft:unregister", "register", "unregister");

    private final Messages words;

    public ChannelGuard(Messages words) {
        this.words = Objects.requireNonNull(words, "words");
    }

    @Subscribe
    public void onClosed(PlayerChannelUnregisterEvent event) {
        closed(event.getPlayer(), event.getChannels());
    }

    @Subscribe(priority = EARLY)
    public void onMessage(PluginMessageEvent event) {
        dropped(event);
    }

    void closed(Player player, List<ChannelIdentifier> channels) {
        if (channels.stream().anyMatch(channel -> channel.getId().equals(Claims.CHANNEL))) {
            player.disconnect(words.render(player, Keys.KICK_NETWORK_CHANNEL));
        }
    }

    void dropped(PluginMessageEvent event) {
        if (!(event.getSource() instanceof Player)
                || !REGISTERING.contains(event.getIdentifier().getId().toLowerCase(Locale.ROOT))) {
            return;
        }
        for (String channel : new String(event.getData(), StandardCharsets.UTF_8).split("\0", -1)) {
            if (channel.strip().equals(Claims.CHANNEL)) {
                event.setResult(PluginMessageEvent.ForwardResult.handled());
                return;
            }
        }
    }
}
