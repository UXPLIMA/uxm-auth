package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.api.AccountType;
import com.uxplima.auth.api.AuthApi;
import com.uxplima.auth.api.LoginWay;
import com.uxplima.auth.application.SessionsAuthApi;
import com.uxplima.auth.domain.state.AuthMethod;

public final class ProxyAuthApi implements AuthApi {

    private final ProxySessions sessions;

    public ProxyAuthApi(ProxySessions sessions) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
    }

    @Override
    public boolean isAuthenticated(UUID player) {
        return sessions.way(Objects.requireNonNull(player, "player")).isPresent();
    }

    @Override
    public Optional<LoginWay> method(UUID player) {
        return sessions.way(Objects.requireNonNull(player, "player")).map(SessionsAuthApi::way);
    }

    @Override
    public Optional<AccountType> kind(UUID player) {
        return sessions.way(Objects.requireNonNull(player, "player")).flatMap(ProxyAuthApi::proven);
    }

    private static Optional<AccountType> proven(AuthMethod way) {
        return switch (way) {
            case PASSWORD, REGISTERED -> Optional.of(AccountType.CRACKED);
            case PREMIUM -> Optional.of(AccountType.PREMIUM);
            case BEDROCK -> Optional.of(AccountType.BEDROCK);
            case SESSION, FORCED, NETWORK, NETWORK_SESSION -> Optional.empty();
        };
    }
}
