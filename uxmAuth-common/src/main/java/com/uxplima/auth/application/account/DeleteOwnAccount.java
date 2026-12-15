package com.uxplima.auth.application.account;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.factor.FactorCheck;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.application.staff.Unregister;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.hash.Verification;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.auth.domain.password.Password;
import com.uxplima.auth.domain.state.AuthState;
import org.jspecify.annotations.Nullable;

public final class DeleteOwnAccount {

    public sealed interface Deleted {
        record Asked(Duration window, boolean byCode) implements Deleted {}

        record Removed() implements Deleted {}

        record WrongProof() implements Deleted {}

        record NotAsked() implements Deleted {}

        record NotLoggedIn() implements Deleted {}

        record NoProof() implements Deleted {}

        record Banned(Duration lasts) implements Deleted {
            public Banned {
                Objects.requireNonNull(lasts, "lasts");
            }
        }

        record Locked(Duration left) implements Deleted {
            public Locked {
                Objects.requireNonNull(left, "left");
            }
        }
    }

    public record Guards(LogIn.Failures failures, LogIn.Lockout lockout) {
        public Guards {
            Objects.requireNonNull(failures, "failures");
            Objects.requireNonNull(lockout, "lockout");
        }
    }

    public record Tables(Sessions sessions, AccountRepository accounts, Factors factors, Unregister unregister) {
        public Tables {
            Objects.requireNonNull(sessions, "sessions");
            Objects.requireNonNull(accounts, "accounts");
            Objects.requireNonNull(factors, "factors");
            Objects.requireNonNull(unregister, "unregister");
        }
    }

    private final Tables tables;
    private final FactorCheck codes;
    private final Hashing hashing;
    private final HashingLane lane;
    private final Supplier<Duration> window;
    private final Clock clock;
    private final Guards guards;

    private final Map<UUID, Instant> asked = new ConcurrentHashMap<>();

    public DeleteOwnAccount(
            Sessions sessions,
            AccountRepository accounts,
            Factors factors,
            FactorCheck codes,
            Hashing hashing,
            HashingLane lane,
            Unregister unregister,
            Supplier<Duration> window,
            Clock clock,
            Guards guards) {
        this.guards = Objects.requireNonNull(guards, "guards");
        this.tables = new Tables(sessions, accounts, factors, unregister);
        this.codes = Objects.requireNonNull(codes, "codes");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.window = Objects.requireNonNull(window, "window");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Deleted ask(UUID connection) {
        Optional<Account> account = loggedIn(Objects.requireNonNull(connection, "connection"));
        if (account.isEmpty()) {
            return new Deleted.NotLoggedIn();
        }
        boolean byCode = tables.factors().app(account.get().id()).isPresent();
        if (!byCode && account.get().password() == null) {
            return new Deleted.NoProof();
        }
        Instant now = clock.instant();
        letGoClosed(now);
        asked.compute(connection, (key, before) -> now);
        return new Deleted.Asked(window.get(), byCode);
    }

    private void letGoClosed(Instant now) {
        Duration open = window.get();
        for (UUID key : asked.keySet()) {
            asked.compute(key, (id, at) -> at == null || now.isAfter(at.plus(open)) ? null : at);
        }
    }

    public CompletableFuture<Deleted> confirm(UUID connection, String proof, String address) {
        Objects.requireNonNull(proof, "proof");
        Objects.requireNonNull(address, "address");
        Optional<Account> account = loggedIn(Objects.requireNonNull(connection, "connection"));
        if (account.isEmpty()) {
            return CompletableFuture.completedFuture(new Deleted.NotLoggedIn());
        }
        Instant at = take(connection);
        if (at == null || clock.instant().isAfter(at.plus(window.get()))) {
            return CompletableFuture.completedFuture(new Deleted.NotAsked());
        }
        Account owner = account.get();
        String host =
                tables.sessions().held(connection).map(Sessions.Held::host).orElse("");
        return lane.submit(() -> proved(owner, proof, address, host));
    }

    private Deleted proved(Account owner, String proof, String address, String host) {
        LogIn.Lockout.Try.Taken taken;
        switch (guards.lockout().take(owner.id())) {
            case LogIn.Lockout.Try.Refused refused -> {
                return new Deleted.Locked(refused.left());
            }
            case LogIn.Lockout.Try.Taken took -> taken = took;
        }
        if (proves(owner, proof)) {
            guards.lockout().right(taken);
            return remove(owner);
        }
        Optional<Duration> banned = guards.failures().failed(address, host);
        if (banned.isPresent()) {
            return new Deleted.Banned(banned.get());
        }
        return taken.locks().<Deleted>map(Deleted.Locked::new).orElseGet(Deleted.WrongProof::new);
    }

    int open() {
        return asked.size();
    }

    private Deleted remove(Account owner) {
        tables.unregister().remove(owner.name(), Bulletin.By.OWNER);
        return new Deleted.Removed();
    }

    private boolean proves(Account owner, String proof) {
        if (tables.factors().app(owner.id()).isPresent()) {
            return codes.appOrBackup(owner.id(), proof, clock.instant());
        }
        PasswordHash stored =
                tables.accounts().findById(owner.id()).map(Account::password).orElse(null);
        if (stored == null) {
            return false;
        }
        try (Password typed = Password.of(proof)) {
            return !(hashing.verify(typed, stored) instanceof Verification.Wrong);
        }
    }

    private Optional<Account> loggedIn(UUID connection) {
        return tables.sessions()
                .state(connection)
                .filter(AuthState.Authenticated.class::isInstance)
                .map(state -> ((AuthState.Authenticated) state).account());
    }

    private @Nullable Instant take(UUID connection) {
        AtomicReference<@Nullable Instant> taken = new AtomicReference<>();
        asked.compute(connection, (key, at) -> {
            taken.set(at);
            return null;
        });
        return taken.get();
    }
}
