package com.uxplima.auth.velocity.adapter.outbound.limbo;

import java.util.Objects;

import com.uxplima.auth.adapter.outbound.AuthSettings;

final class HeldSpot {

    private static final double SLACK = 0.1;

    private AuthSettings.Spot spot;

    HeldSpot(AuthSettings.Spot spawn) {
        this.spot = Objects.requireNonNull(spawn, "spawn");
    }

    AuthSettings.Spot spot() {
        return spot;
    }

    void look(float yaw, float pitch) {
        spot = new AuthSettings.Spot(spot.x(), spot.y(), spot.z(), yaw, pitch);
    }

    boolean isLeftBy(double x, double y, double z) {
        return Math.abs(x - spot.x()) > SLACK || Math.abs(y - spot.y()) > SLACK || Math.abs(z - spot.z()) > SLACK;
    }
}
