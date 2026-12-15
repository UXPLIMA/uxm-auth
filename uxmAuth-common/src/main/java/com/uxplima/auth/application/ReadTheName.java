package com.uxplima.auth.application;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.NameVerdict;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.state.Attempts;
import com.uxplima.auth.domain.state.AuthState;

public final class ReadTheName {

    public sealed interface Reading {

        record Refused(NameVerdict verdict) implements Reading {
            public Refused {
                Objects.requireNonNull(verdict, "verdict");
            }
        }

        record Opens(AuthState state) implements Reading {
            public Opens {
                Objects.requireNonNull(state, "state");
            }
        }
    }

    private final AccountRepository accounts;
    private final Supplier<NamePolicy> policy;
    private final IntSupplier maxAttempts;

    public ReadTheName(AccountRepository accounts, Supplier<NamePolicy> policy, IntSupplier maxAttempts) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.maxAttempts = Objects.requireNonNull(maxAttempts, "maxAttempts");
    }

    public Reading read(String raw) {
        Objects.requireNonNull(raw, "raw");
        NameVerdict verdict = policy.get().check(raw);
        if (!(verdict instanceof NameVerdict.Accepted accepted)) {
            return new Reading.Refused(verdict);
        }
        Optional<Account> account = accounts.findByName(accepted.name());
        if (account.isPresent() && !account.get().name().value().equals(raw)) {
            return new Reading.Refused(new NameVerdict.WrongCase(account.get().name()));
        }
        return new Reading.Opens(waitingFor(accepted.name(), account));
    }

    public Reading readMarked(String raw, DomainMark mark) {
        Objects.requireNonNull(raw, "raw");
        Objects.requireNonNull(mark, "mark");
        NameVerdict verdict = policy.get().check(raw);
        if (!(verdict instanceof NameVerdict.Accepted accepted)) {
            return new Reading.Refused(verdict);
        }
        if (raw.length() > mark.longestName()) {
            return new Reading.Refused(new NameVerdict.TooLong(mark.longestName()));
        }
        PlayerName marked = mark.on(accepted.name());
        Optional<Account> account = accounts.findByName(marked);
        if (account.isPresent() && !account.get().name().value().equals(marked.value())) {
            return new Reading.Refused(new NameVerdict.WrongCase(account.get().name()));
        }
        return new Reading.Opens(waitingFor(marked, account));
    }

    public Optional<NameVerdict> readBedrock(String raw) {
        return policy.get().blockedIn(Objects.requireNonNull(raw, "raw")).map(NameVerdict.Blocked::new);
    }

    public UUID newcomerId(UUID wanted) {
        UUID id = Objects.requireNonNull(wanted, "wanted");
        while (accounts.findById(id).isPresent()) {
            id = UUID.randomUUID();
        }
        return id;
    }

    public AuthState waiting(PlayerName name) {
        Objects.requireNonNull(name, "name");
        return waitingFor(name, accounts.findByName(name));
    }

    private AuthState waitingFor(PlayerName name, Optional<Account> account) {
        return account.<AuthState>map(found -> new AuthState.Registered(found, Attempts.fresh(maxAttempts.getAsInt())))
                .orElseGet(() -> new AuthState.Unregistered(name));
    }
}
