package com.uxplima.auth.paper.adapter.outbound.network;

import java.util.Objects;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.uxmlib.health.HealthCheck;
import com.uxplima.uxmlib.health.HealthResult;

public final class NetworkHealth implements HealthCheck {

    private final NetworkMember member;

    private NetworkHealth(NetworkMember member) {
        this.member = Objects.requireNonNull(member, "member");
    }

    public static HealthCheck of(NetworkMember member) {
        return new NetworkHealth(member);
    }

    @Override
    public String name() {
        return "network";
    }

    @Override
    public HealthResult check() {
        return switch (member.state()) {
            case OFF -> HealthResult.ok(Keys.DOCTOR_NETWORK_OFF);
            case IGNORED -> HealthResult.fail(Keys.DOCTOR_NETWORK_IGNORED);
            case QUIET -> HealthResult.ok(Keys.DOCTOR_NETWORK_QUIET);
            case ON -> HealthResult.ok(Keys.DOCTOR_NETWORK_ON, "name", member.name());
            case REFUSED -> HealthResult.fail(Keys.DOCTOR_NETWORK_REFUSED);
            case NO_SECRET -> HealthResult.fail(Keys.DOCTOR_NETWORK_NO_SECRET);
        };
    }
}
