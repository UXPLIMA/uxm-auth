package com.uxplima.auth.application.staff;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.NetworkEvents;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;

public final class ForceLogin {

    public enum Asked {
        ASKED,
        UNKNOWN
    }

    private final AccountRepository accounts;
    private final Sessions sessions;
    private final NetworkEvents events;
    private final Clock clock;

    public ForceLogin(AccountRepository accounts, Sessions sessions, NetworkEvents events, Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Asked ask(PlayerName name) {
        Optional<Account> account = accounts.findByName(Objects.requireNonNull(name, "name"));
        account.ifPresent(found ->
                events.publish(new Bulletin.LetIn(found.id(), UUID.randomUUID().toString())));
        return account.isPresent() ? Asked.ASKED : Asked.UNKNOWN;
    }

    public Optional<AuthState.Authenticated> admit(UUID connection, String address) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(address, "address");
        Instant now = clock.instant();
        AtomicReference<AuthState.Authenticated> let = new AtomicReference<>();
        sessions.update(
                connection,
                state -> waiting(state)
                        .map(account -> {
                            AuthState.Authenticated in =
                                    new AuthState.Authenticated(account.loggedIn(now, address), AuthMethod.FORCED);
                            let.set(in);
                            return (AuthState) in;
                        })
                        .orElse(state));
        Optional<AuthState.Authenticated> in = Optional.ofNullable(let.get());
        in.ifPresent(found -> accounts.recordLogin(found.account().id(), now, address));
        return in;
    }

    private static Optional<Account> waiting(AuthState state) {
        return switch (state) {
            case AuthState.Registered registered -> Optional.of(registered.account());
            case AuthState.Replacing replacing -> Optional.of(replacing.account());
            case AuthState.SecondFactor second -> Optional.of(second.account());
            case AuthState.SettingUp setting -> Optional.of(setting.account());
            case AuthState.Unregistered unregistered -> Optional.empty();
            case AuthState.Authenticated authenticated -> Optional.empty();
        };
    }
}
