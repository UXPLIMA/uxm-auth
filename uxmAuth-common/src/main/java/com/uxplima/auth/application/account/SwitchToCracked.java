package com.uxplima.auth.application.account;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import com.uxplima.auth.application.ChangePassword;
import com.uxplima.auth.application.ChangeResult;
import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.staff.MarkKind;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.hash.Verification;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.auth.domain.password.Password;
import com.uxplima.auth.domain.password.PasswordVerdict;
import com.uxplima.auth.domain.state.AuthState;

public final class SwitchToCracked {

    public sealed interface Switched {
        record Done() implements Switched {}

        record WrongPassword() implements Switched {}

        record Refused(PasswordVerdict verdict) implements Switched {}

        record NotPremium() implements Switched {}

        record NotLoggedIn() implements Switched {}
    }

    private final Sessions sessions;
    private final AccountRepository accounts;
    private final Hashing hashing;
    private final HashingLane lane;
    private final ChangePassword change;
    private final MarkKind mark;
    private final LogIn.Lockout lockout;

    public SwitchToCracked(
            Sessions sessions,
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            ChangePassword change,
            MarkKind mark) {
        this(sessions, accounts, hashing, lane, change, mark, LogIn.Lockout.NONE);
    }

    public SwitchToCracked(
            Sessions sessions,
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            ChangePassword change,
            MarkKind mark,
            LogIn.Lockout lockout) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.change = Objects.requireNonNull(change, "change");
        this.mark = Objects.requireNonNull(mark, "mark");
        this.lockout = Objects.requireNonNull(lockout, "lockout");
    }

    public CompletableFuture<Switched> confirm(UUID connection, String typed) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(typed, "typed");
        Optional<Account> owner = sessions.state(connection)
                .filter(AuthState.Authenticated.class::isInstance)
                .flatMap(state -> accounts.findById(
                        ((AuthState.Authenticated) state).account().id()));
        if (owner.isEmpty()) {
            return CompletableFuture.completedFuture(new Switched.NotLoggedIn());
        }
        Account account = owner.get();
        if (account.kind() != AccountKind.PREMIUM) {
            return CompletableFuture.completedFuture(new Switched.NotPremium());
        }
        PasswordHash stored = account.password();
        if (stored == null) {
            return change.replace(connection, Password.of(typed)).thenApply(result -> afterFirst(account, result));
        }
        return lane.submit(() -> {
            if (!(lockout.take(account.id()) instanceof LogIn.Lockout.Try.Taken taken)) {
                return new Switched.WrongPassword();
            }
            if (!matches(typed, stored)) {
                return new Switched.WrongPassword();
            }
            lockout.right(taken);
            return switched(account);
        });
    }

    private Switched afterFirst(Account account, ChangeResult result) {
        return switch (result) {
            case ChangeResult.Changed changed -> switched(account);
            case ChangeResult.Replaced replaced -> switched(account);
            case ChangeResult.Rejected rejected -> new Switched.Refused(rejected.verdict());
            case ChangeResult.WrongOld wrongOld -> new Switched.WrongPassword();
            case ChangeResult.NotLoggedIn notLoggedIn -> new Switched.NotLoggedIn();
            case ChangeResult.Gone gone -> new Switched.NotLoggedIn();
            case ChangeResult.ChangedElsewhere elsewhere -> new Switched.NotLoggedIn();
            case ChangeResult.Banned banned -> new Switched.WrongPassword();
            case ChangeResult.Locked locked -> new Switched.WrongPassword();
        };
    }

    private Switched switched(Account account) {
        return mark.cracked(account.name(), Bulletin.By.OWNER) == MarkKind.Marked.DONE
                ? new Switched.Done()
                : new Switched.NotPremium();
    }

    private boolean matches(String typed, PasswordHash stored) {
        try (Password password = Password.of(typed)) {
            return !(hashing.verify(password, stored) instanceof Verification.Wrong);
        }
    }
}
