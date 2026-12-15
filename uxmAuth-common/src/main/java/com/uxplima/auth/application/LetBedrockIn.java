package com.uxplima.auth.application;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.state.Attempts;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;

public final class LetBedrockIn {

    private final AccountRepository accounts;
    private final IntSupplier maxAttempts;
    private final Clock clock;

    public LetBedrockIn(AccountRepository accounts, IntSupplier maxAttempts, Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.maxAttempts = Objects.requireNonNull(maxAttempts, "maxAttempts");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public AuthState admit(UUID connection, PlayerName name, boolean linked, String address) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(address, "address");
        Optional<Account> found = accounts.findByName(name);
        if (found.isEmpty()) {
            Account fresh = new Account(
                    connection, name, AccountKind.BEDROCK, null, null, clock.instant(), address, null, null);
            if (accounts.insert(fresh) instanceof AccountRepository.Inserted) {
                return new AuthState.Authenticated(fresh.loggedIn(clock.instant(), address), AuthMethod.BEDROCK);
            }
            found = accounts.findByName(name);
        }
        Account account = found.orElseThrow(() -> new IllegalStateException("the account of " + name + " vanished"));
        boolean theirs = account.id().equals(connection) && (account.kind() == AccountKind.BEDROCK || linked);
        if (!theirs) {
            return new AuthState.Registered(account, Attempts.fresh(maxAttempts.getAsInt()));
        }
        Instant now = clock.instant();
        accounts.recordLogin(account.id(), now, address);
        return new AuthState.Authenticated(account.loggedIn(now, address), AuthMethod.BEDROCK);
    }
}
