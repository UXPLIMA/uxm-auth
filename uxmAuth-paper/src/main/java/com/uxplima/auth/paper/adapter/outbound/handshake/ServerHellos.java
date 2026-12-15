package com.uxplima.auth.paper.adapter.outbound.handshake;

import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.Optional;
import java.util.logging.Logger;

import com.uxplima.auth.adapter.outbound.PremiumStartLine;
import com.uxplima.auth.domain.premium.NameRule;
import com.uxplima.auth.handshake.Handshake;
import com.uxplima.auth.handshake.HandshakeResults;
import com.uxplima.auth.handshake.HelloDoor;
import com.uxplima.auth.handshake.HelloOutcome;
import com.uxplima.auth.paper.adapter.inbound.listener.Hellos;

public final class ServerHellos implements Hellos, AutoCloseable {

    private final HandshakeResults results = new HandshakeResults();
    private final boolean installed;

    private ServerHellos(boolean installed) {
        this.installed = installed;
    }

    public static ServerHellos startOn(HelloDoor door, Logger logger) {
        return startOn(door, logger, NameRule.AUTOMATIC);
    }

    public static ServerHellos startOn(HelloDoor door, Logger logger, NameRule rule) {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(door, "door");
        Objects.requireNonNull(logger, "logger");
        ServerHellos hellos;
        try {
            Optional<String> why = Handshake.whyNot();
            if (why.isPresent()) {
                logger.warning("Premium auto-login is off: " + why.get());
                return new ServerHellos(false);
            }
            hellos = new ServerHellos(true);
            Handshake.install(door, hellos.results, logger);
        } catch (LinkageError notThisServer) {
            logger.warning("Premium auto-login is off: this server is not the Paper this uxmAuth was built for ("
                    + notThisServer.getMessage() + ")");
            return new ServerHellos(false);
        }
        logger.info(onLine(rule));
        return hellos;
    }

    static String onLine(NameRule rule) {
        return PremiumStartLine.of(rule, "the door");
    }

    @Override
    public boolean installed() {
        return installed;
    }

    @Override
    public Optional<HelloOutcome> take(InetSocketAddress address) {
        return results.take(Objects.requireNonNull(address, "address"));
    }

    @Override
    public boolean takeBedrock(InetSocketAddress address) {
        return results.takeBedrock(Objects.requireNonNull(address, "address"));
    }

    @Override
    public void close() {
        if (installed) {
            Handshake.uninstall();
        }
    }
}
