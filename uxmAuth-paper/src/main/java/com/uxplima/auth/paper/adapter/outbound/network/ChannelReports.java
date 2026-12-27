package com.uxplima.auth.paper.adapter.outbound.network;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRegisterChannelEvent;
import org.bukkit.event.player.PlayerUnregisterChannelEvent;
import org.bukkit.plugin.Plugin;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.paper.adapter.inbound.hold.Reports;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.scheduler.TaskHandle;
import com.uxplima.uxmlib.text.message.Messages;

public final class ChannelReports implements Reports, Listener {

    private static final Duration UNDELIVERED = Duration.ofSeconds(10);

    private final Plugin plugin;
    private final Supplier<Optional<Claims>> claims;
    private final Supplier<String> here;
    private final Clock clock;
    private final Scheduler scheduler;
    private final Messages messages;
    private final Map<UUID, Claim.Standing> waiting = new ConcurrentHashMap<>();

    private final AtomicBoolean proxyOpens = new AtomicBoolean();

    public ChannelReports(
            Plugin plugin,
            Supplier<Optional<Claims>> claims,
            Supplier<String> here,
            Clock clock,
            Scheduler scheduler,
            Messages messages) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.claims = Objects.requireNonNull(claims, "claims");
        this.here = Objects.requireNonNull(here, "here");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    public void opened(Player player) {
        Objects.requireNonNull(player, "player");
        Claim.Standing[] taken = new Claim.Standing[1];
        waiting.computeIfPresent(player.getUniqueId(), (id, standing) -> {
            taken[0] = standing;
            return null;
        });
        if (taken[0] != null) {
            send(player, taken[0]);
        }
    }

    public void closed(Player player, String channel) {
        Objects.requireNonNull(player, "player");
        if (Claims.CHANNEL.equals(channel) && claims.get().isPresent()) {
            cutOff(player, Keys.KICK_NETWORK_CHANNEL);
        }
    }

    public void left(Player player) {
        waiting.computeIfPresent(Objects.requireNonNull(player, "player").getUniqueId(), (id, standing) -> null);
    }

    @EventHandler
    public void onChannel(PlayerRegisterChannelEvent event) {
        if (Claims.CHANNEL.equals(event.getChannel())) {
            proxyOpens.set(true);
        }
        opened(event.getPlayer());
    }

    @EventHandler
    public void onChannelClosed(PlayerUnregisterChannelEvent event) {
        closed(event.getPlayer(), event.getChannel());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        left(event.getPlayer());
    }

    @Override
    public void loggedIn(Player player, AuthMethod method) {
        send(player, new Claim.LoggedIn(Objects.requireNonNull(method, "method")));
    }

    @Override
    public void waiting(Player player) {
        send(player, new Claim.Waiting(false, false, false));
    }

    private void send(Player player, Claim.Standing standing) {
        Objects.requireNonNull(player, "player");
        if (claims.get().isPresent() && !player.getListeningPluginChannels().contains(Claims.CHANNEL)) {
            waiting.compute(player.getUniqueId(), (id, earlier) -> standing);
            if (standing instanceof Claim.Waiting) {
                TaskHandle unused = scheduler.entityLater(player, UNDELIVERED, () -> undelivered(player));
            }
            return;
        }
        String server = here.get();
        if (server.isBlank()) {
            return;
        }
        claims.get()
                .ifPresent(signer -> player.sendPluginMessage(
                        plugin,
                        Claims.CHANNEL,
                        signer.sign(
                                        new Claim(
                                                player.getUniqueId(),
                                                player.getName(),
                                                server,
                                                standing,
                                                clock.instant(),
                                                UUID.randomUUID().toString()),
                                        Claim.Direction.TO_PROXY)
                                .getBytes(StandardCharsets.UTF_8)));
    }

    private void undelivered(Player player) {
        if (proxyOpens.get() && player.isOnline() && waiting.get(player.getUniqueId()) instanceof Claim.Waiting) {
            waiting.remove(player.getUniqueId());
            player.kick(messages.render(player, Keys.KICK_NETWORK_CLAIM));
        }
    }

    private void cutOff(Player player, Keys why) {
        TaskHandle unused = scheduler.entity(player, () -> {
            if (player.isOnline()) {
                player.kick(messages.render(player, why));
            }
        });
    }
}
