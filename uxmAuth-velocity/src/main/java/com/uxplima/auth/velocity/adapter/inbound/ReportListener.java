package com.uxplima.auth.velocity.adapter.inbound;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Consumer;
import java.util.function.Supplier;

import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.network.Claims;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ServerConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import org.slf4j.Logger;

public final class ReportListener {

    public static final MinecraftChannelIdentifier CHANNEL = MinecraftChannelIdentifier.from(Claims.CHANNEL);

    private final ProxySessions sessions;
    private final Supplier<Optional<Claims>> claims;
    private final Clock clock;
    private final Logger logger;
    private final Consumer<Player> loggedIn;

    public ReportListener(
            ProxySessions sessions,
            Supplier<Optional<Claims>> claims,
            Clock clock,
            Logger logger,
            Consumer<Player> loggedIn) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.claims = Objects.requireNonNull(claims, "claims");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.loggedIn = Objects.requireNonNull(loggedIn, "loggedIn");
    }

    @Subscribe
    public void onMessage(PluginMessageEvent event) {
        read(event);
    }

    void read(PluginMessageEvent event) {
        if (!event.getIdentifier().getId().equals(Claims.CHANNEL)) {
            return;
        }
        event.setResult(PluginMessageEvent.ForwardResult.handled());
        if (!(event.getSource() instanceof ServerConnection server)) {
            return;
        }
        Player player = server.getPlayer();
        Optional<Claims> reader = claims.get();
        if (reader.isEmpty()) {
            return;
        }
        String text = new String(event.getData(), StandardCharsets.UTF_8);
        switch (reader.get()
                .read(
                        text,
                        Claim.Direction.TO_PROXY,
                        player.getUniqueId(),
                        player.getUsername(),
                        server.getServerInfo().getName(),
                        clock.instant())) {
            case Claims.Reading.Valid valid -> {
                switch (valid.claim().standing()) {
                    case Claim.LoggedIn in -> {
                        sessions.reported(player.getUniqueId(), in.method());
                        loggedIn.accept(player);
                    }
                    case Claim.Waiting waiting -> sessions.loggedOut(player.getUniqueId());
                    case Claim.Code code -> {}
                }
            }
            case Claims.Reading.Refused refused ->
                logger.warn(
                        "The report of {} about {} was refused ({}). {}",
                        server.getServerInfo().getName(),
                        DoorListener.printable(player.getUsername()),
                        refused.why().name(),
                        refused.why().advice());
        }
    }
}
