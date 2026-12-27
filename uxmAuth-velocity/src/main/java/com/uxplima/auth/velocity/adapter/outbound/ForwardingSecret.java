package com.uxplima.auth.velocity.adapter.outbound;

import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.domain.network.NetworkSecret;
import com.velocitypowered.api.proxy.config.ProxyConfig;

public final class ForwardingSecret {

    private static final String MODERN = "MODERN";

    private ForwardingSecret() {}

    public static Optional<NetworkSecret> of(ProxyConfig config) {
        Objects.requireNonNull(config, "config");
        try {
            Object mode =
                    config.getClass().getMethod("getPlayerInfoForwardingMode").invoke(config);
            Object secret = config.getClass().getMethod("getForwardingSecret").invoke(config);
            return mode instanceof Enum<?> named && named.name().equals(MODERN) && secret instanceof byte[] bytes
                    ? NetworkSecret.fromForwarding(bytes)
                    : Optional.empty();
        } catch (ReflectiveOperationException anotherVelocity) {
            return Optional.empty();
        }
    }
}
