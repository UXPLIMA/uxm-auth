package com.uxplima.auth.velocity.bootstrap;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.BooleanSupplier;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import com.google.inject.Inject;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.velocity.adapter.inbound.LockedProxyDoor;
import com.uxplima.uxmlib.text.message.Messages;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.proxy.ProxyInitializeEvent;
import com.velocitypowered.api.plugin.annotation.DataDirectory;
import com.velocitypowered.api.proxy.ProxyServer;
import org.bstats.velocity.Metrics;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class AuthVelocityPlugin {

    private static final int METRICS_ID = 36276;

    private final ProxyServer proxy;
    private final Logger logger;
    private final Path dataDirectory;
    private final Metrics.Factory metrics;

    @Inject
    public AuthVelocityPlugin(
            ProxyServer proxy, Logger logger, @DataDirectory Path dataDirectory, Metrics.Factory metrics) {
        this.proxy = Objects.requireNonNull(proxy, "proxy");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.dataDirectory = Objects.requireNonNull(dataDirectory, "dataDirectory");
        this.metrics = Objects.requireNonNull(metrics, "metrics");
    }

    @Subscribe
    public void onProxyInitialize(ProxyInitializeEvent event) {
        Objects.requireNonNull(event, "event");
        ProxyModule module = new ProxyModule(this, proxy, logger, dataDirectory);
        if (!started(module::wire, logger)) {
            lock(module);
            return;
        }
        metrics.make(this, METRICS_ID);
    }

    static boolean started(BooleanSupplier wire, Logger logger) {
        try {
            return wire.getAsBoolean();
        } catch (Throwable failed) {
            logger.error("uxmAuth could not start: {}", failed.getMessage(), failed);
            return false;
        }
    }

    private void lock(ProxyModule module) {
        try {
            module.shutdown();
        } catch (Throwable halfBuilt) {
            logger.warn("What the failed start had opened did not all close", halfBuilt);
        }
        try {
            proxy.getEventManager().unregisterListeners(this);
        } catch (Throwable stuck) {
            logger.warn("The listeners of the failed start could not all be removed", stuck);
        }
        proxy.getEventManager().register(this, new LockedProxyDoor(reason(module.messages())));
        logger.error("Every login is refused until uxmAuth starts. Fix the cause above, then restart.");
    }

    static Component reason(@Nullable Messages words) {
        if (words != null) {
            try {
                return words.render(Audience.empty(), Keys.START_FAILED_KICK);
            } catch (Throwable unreadable) {
                // ignored
            }
        }
        return LockedProxyDoor.defaultReason();
    }
}
