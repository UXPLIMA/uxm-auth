package com.uxplima.auth.paper.adapter.outbound.network;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import java.util.logging.Logger;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.auth.domain.network.Joining;
import com.uxplima.auth.domain.network.NetworkSecret;
import com.uxplima.auth.domain.network.Nonces;
import com.uxplima.auth.handshake.VelocityForwarding;

public final class NetworkMember {

    public enum State {
        OFF,
        IGNORED,
        QUIET,
        ON,
        REFUSED,
        NO_SECRET
    }

    private enum Heard {
        NOTHING,
        TAKEN,
        REFUSED
    }

    private final Supplier<AuthSettings.Network> network;
    private final Optional<NetworkSecret> forwarded;
    private final Logger logger;
    private final Nonces seen = new Nonces();
    private final AtomicBoolean warnedOfNoSecret = new AtomicBoolean();
    private final AtomicBoolean ignored = new AtomicBoolean();

    private volatile Heard heard = Heard.NOTHING;
    private volatile String calledBy = "";

    public NetworkMember(Supplier<AuthSettings.Network> network, Optional<NetworkSecret> forwarded, Logger logger) {
        this.network = Objects.requireNonNull(network, "network");
        this.forwarded = Objects.requireNonNull(forwarded, "forwarded");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public static NetworkMember of(Supplier<AuthSettings.Network> network, Logger logger) {
        Optional<NetworkSecret> forwarded;
        try {
            forwarded = VelocityForwarding.networkSecret();
        } catch (LinkageError notThisServer) {
            forwarded = Optional.empty();
        }
        return new NetworkMember(network, forwarded, logger);
    }

    public void start() {
        AuthSettings.Network now = network.get();
        if (now.joining() == Joining.ALWAYS && secret().isEmpty()) {
            throw new IllegalStateException("network.enabled is true, network.secret is empty and this server is not"
                    + " behind Velocity's modern forwarding with a secret of 12 characters or more. Turn modern"
                    + " forwarding on, or write the proxy's secret into network.secret.");
        }
        if (joined()) {
            logger.info("This server is part of a network, signed with "
                    + (now.secret().isBlank() ? "a key made from Velocity's forwarding secret." : "network.secret."));
        }
    }

    public Optional<NetworkSecret> secret() {
        String written = network.get().secret();
        return written.isBlank() ? forwarded : Optional.of(NetworkSecret.parse(written));
    }

    public boolean guessedTheSecret() {
        AuthSettings.Network now = network.get();
        return now.joining() == Joining.AUTO && now.secret().isBlank();
    }

    public Optional<NetworkSecret> forwarded() {
        return forwarded;
    }

    public boolean joined() {
        return switch (network.get().joining()) {
            case ALWAYS -> true;
            case NEVER -> false;
            case AUTO -> secret().isPresent();
        };
    }

    public Optional<Claims> claims() {
        if (!joined()) {
            return Optional.empty();
        }
        Optional<NetworkSecret> key = secret();
        if (key.isEmpty()) {
            if (!warnedOfNoSecret.getAndSet(true)) {
                logger.severe("network.enabled is true and there is no secret, so no login of the proxy is taken and"
                        + " every player is asked the password. Write the proxy's secret into network.secret.");
            }
            return Optional.empty();
        }
        warnedOfNoSecret.set(false);
        return Optional.of(new Claims(key.get(), network.get().claimFor(), seen));
    }

    public String writtenName() {
        return network.get().serverName();
    }

    public String name() {
        String written = writtenName();
        return written.isBlank() ? calledBy : written;
    }

    public void took(String server) {
        this.calledBy = Objects.requireNonNull(server, "server");
        this.heard = Heard.TAKEN;
    }

    public void refused() {
        this.heard = Heard.REFUSED;
    }

    public void passedOver() {
        if (!joined() && !ignored.getAndSet(true)) {
            logger.warning("The proxy passes logins on to this server, but the network is off here, so players are"
                    + " asked the password again. Set network.enabled to auto in network.conf and restart.");
        }
    }

    public State state() {
        if (!joined()) {
            return ignored.get() ? State.IGNORED : State.OFF;
        }
        if (secret().isEmpty()) {
            return State.NO_SECRET;
        }
        return switch (heard) {
            case NOTHING -> State.QUIET;
            case TAKEN -> State.ON;
            case REFUSED -> State.REFUSED;
        };
    }
}
