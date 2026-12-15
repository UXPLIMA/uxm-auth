package com.uxplima.auth.application;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.IntSupplier;

import com.uxplima.auth.application.port.RememberedSessions;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.state.Attempts;
import com.uxplima.auth.domain.state.AuthState;
import org.jspecify.annotations.Nullable;

public final class LogOut {

    public enum Result {
        LOGGED_OUT,
        NOT_LOGGED_IN,
        NO_PASSWORD
    }

    public enum Ended {
        LOGGED_OUT,
        BACK_TO_PASSWORD,
        UNTOUCHED,
        NO_PASSWORD
    }

    private final Sessions sessions;
    private final IntSupplier maxAttempts;
    private final RememberedSessions remembered;

    public LogOut(Sessions sessions, IntSupplier maxAttempts, RememberedSessions remembered) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.maxAttempts = Objects.requireNonNull(maxAttempts, "maxAttempts");
        this.remembered = Objects.requireNonNull(remembered, "remembered");
    }

    public Result run(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        AtomicReference<Result> result = new AtomicReference<>(Result.NOT_LOGGED_IN);
        sessions.update(connection, current -> {
            if (!(current instanceof AuthState.Authenticated authenticated)) {
                return current;
            }
            if (authenticated.account().password() == null) {
                result.set(Result.NO_PASSWORD);
                return current;
            }
            result.set(Result.LOGGED_OUT);
            return new AuthState.Registered(authenticated.account(), Attempts.fresh(maxAttempts.getAsInt()));
        });
        Result done = Objects.requireNonNull(result.get(), "result");
        if (done == Result.LOGGED_OUT) {
            sessions.state(connection)
                    .filter(AuthState.Registered.class::isInstance)
                    .map(state -> ((AuthState.Registered) state).account().id())
                    .ifPresent(remembered::forget);
        }
        return done;
    }

    public Ended end(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        AtomicReference<Ended> result = new AtomicReference<>(Ended.UNTOUCHED);
        sessions.update(connection, current -> {
            Account past = pastThePassword(current);
            if (past == null) {
                result.set(Ended.UNTOUCHED);
                return current;
            }
            if (past.password() == null) {
                result.set(Ended.NO_PASSWORD);
                return current;
            }
            result.set(current instanceof AuthState.Authenticated ? Ended.LOGGED_OUT : Ended.BACK_TO_PASSWORD);
            return new AuthState.Registered(past, Attempts.fresh(maxAttempts.getAsInt()));
        });
        return Objects.requireNonNull(result.get(), "result");
    }

    private static @Nullable Account pastThePassword(AuthState state) {
        return switch (state) {
            case AuthState.Authenticated in -> in.account();
            case AuthState.Replacing replacing -> replacing.account();
            case AuthState.SecondFactor second -> second.account();
            case AuthState.SettingUp setting -> setting.account();
            case AuthState.Registered waiting -> null;
            case AuthState.Unregistered unregistered -> null;
        };
    }
}
