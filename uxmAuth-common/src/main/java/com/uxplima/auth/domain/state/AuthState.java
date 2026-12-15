package com.uxplima.auth.domain.state;

import java.util.Objects;
import java.util.Set;

import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.factor.FactorKind;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.password.PasswordVerdict;
import org.jspecify.annotations.Nullable;

public sealed interface AuthState {

    record Unregistered(PlayerName name, boolean unverified) implements AuthState {
        public Unregistered {
            Objects.requireNonNull(name, "name");
        }

        public Unregistered(PlayerName name) {
            this(name, false);
        }
    }

    record Registered(Account account, Attempts attempts) implements AuthState {
        public Registered {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(attempts, "attempts");
        }
    }

    record Replacing(Account account, PasswordVerdict why) implements AuthState {
        public Replacing {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(why, "why");
        }
    }

    record SecondFactor(
            Account account,
            AuthMethod method,
            Set<FactorKind> kinds,
            Attempts attempts,
            @Nullable PasswordVerdict mustReplace)
            implements AuthState {
        public SecondFactor {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(method, "method");
            kinds = Set.copyOf(Objects.requireNonNull(kinds, "kinds"));
            Objects.requireNonNull(attempts, "attempts");
            if (kinds.isEmpty()) {
                throw new IllegalArgumentException("a second step needs a factor to answer it");
            }
        }

        public SecondFactor failed() {
            return new SecondFactor(account, method, kinds, attempts.failed(), mustReplace);
        }
    }

    record SettingUp(Account account, AuthMethod method) implements AuthState {
        public SettingUp {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(method, "method");
        }

        public Authenticated done() {
            return new Authenticated(account, method);
        }
    }

    record Authenticated(Account account, AuthMethod method) implements AuthState {
        public Authenticated {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(method, "method");
        }
    }
}
