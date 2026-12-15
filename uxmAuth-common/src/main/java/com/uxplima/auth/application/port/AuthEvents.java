package com.uxplima.auth.application.port;

import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.name.PlayerName;

public interface AuthEvents {

    AuthEvents NONE = new AuthEvents() {
        @Override
        public Optional<String> beforeLogin(UUID connection) {
            return Optional.empty();
        }

        @Override
        public Optional<String> beforeRegister(UUID connection) {
            return Optional.empty();
        }

        @Override
        public void wrongPassword(UUID connection, int attemptsLeft) {}

        @Override
        public void passwordChanged(UUID account, PlayerName name) {}

        @Override
        public void unregistered(UUID account, PlayerName name) {}

        @Override
        public void kindSwitched(UUID account, PlayerName name, AccountKind to) {}
    };

    Optional<String> beforeLogin(UUID connection);

    Optional<String> beforeRegister(UUID connection);

    void wrongPassword(UUID connection, int attemptsLeft);

    void passwordChanged(UUID account, PlayerName name);

    void unregistered(UUID account, PlayerName name);

    void kindSwitched(UUID account, PlayerName name, AccountKind to);
}
