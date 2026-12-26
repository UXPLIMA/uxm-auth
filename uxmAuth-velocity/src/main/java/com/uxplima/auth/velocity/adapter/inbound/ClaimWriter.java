package com.uxplima.auth.velocity.adapter.inbound;

import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.auth.domain.network.DialogVersions;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.player.KickedFromServerEvent;
import com.velocitypowered.api.event.player.ServerConnectedEvent;
import com.velocitypowered.api.event.player.ServerPreConnectEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.util.GameProfile;

public final class ClaimWriter {

    public static final String PROPERTY = Claims.PROPERTY;

    private static final short LATE = -1000;

    private static final short EARLY = 1000;

    private final ProxySessions sessions;
    private final Supplier<Optional<Claims>> claims;
    private final Clock clock;

    public ClaimWriter(ProxySessions sessions, Supplier<Optional<Claims>> claims, Clock clock) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.claims = Objects.requireNonNull(claims, "claims");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Subscribe(priority = LATE)
    public void onPreConnect(ServerPreConnectEvent event) {
        if (event.getResult().isAllowed()) {
            claim(
                    event.getPlayer(),
                    event.getResult()
                            .getServer()
                            .map(server -> server.getServerInfo().getName())
                            .orElse(""));
        }
    }

    @Subscribe(priority = EARLY)
    public void onConnected(ServerConnectedEvent event) {
        drop(event.getPlayer());
    }

    @Subscribe(priority = EARLY)
    public void onKicked(KickedFromServerEvent event) {
        drop(event.getPlayer());
    }

    void drop(Player player) {
        List<GameProfile.Property> properties = without(player);
        if (properties.size() != player.getGameProfileProperties().size()) {
            player.setGameProfileProperties(properties);
        }
    }

    void claim(Player player, String server) {
        List<GameProfile.Property> properties = without(player);
        Optional<Claims> signer = claims.get();
        Optional<Claim.Standing> standing = sessions.nextStanding(player.getUniqueId());
        if (signer.isPresent() && standing.isPresent() && !server.isBlank()) {
            Claim claim = new Claim(
                    player.getUniqueId(),
                    player.getUsername(),
                    server,
                    standing.get(),
                    clock.instant(),
                    UUID.randomUUID().toString(),
                    DialogVersions.read(player.getProtocolVersion().getProtocol()));
            properties.add(new GameProfile.Property(PROPERTY, signer.get().sign(claim, Claim.Direction.TO_SERVER), ""));
            sessions.wrote(player.getUniqueId(), claim.nonce());
        }
        player.setGameProfileProperties(properties);
    }

    private static List<GameProfile.Property> without(Player player) {
        List<GameProfile.Property> properties = new ArrayList<>();
        for (GameProfile.Property property : player.getGameProfileProperties()) {
            if (!property.getName().equals(PROPERTY)) {
                properties.add(property);
            }
        }
        return properties;
    }
}
