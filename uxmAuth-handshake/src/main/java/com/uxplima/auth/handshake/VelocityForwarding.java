package com.uxplima.auth.handshake;

import java.nio.charset.StandardCharsets;
import java.util.Optional;

import io.papermc.paper.configuration.GlobalConfiguration;

import com.uxplima.auth.domain.network.NetworkSecret;

public final class VelocityForwarding {

    private VelocityForwarding() {}

    public static Optional<NetworkSecret> networkSecret() {
        GlobalConfiguration.Proxies proxies = GlobalConfiguration.get().proxies;
        return proxies.velocity.enabled
                ? NetworkSecret.fromForwarding(proxies.velocity.secret.getBytes(StandardCharsets.UTF_8))
                : Optional.empty();
    }
}
