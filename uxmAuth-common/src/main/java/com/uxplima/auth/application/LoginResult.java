package com.uxplima.auth.application;

import java.time.Duration;
import java.util.Objects;

import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.password.PasswordVerdict;

public sealed interface LoginResult {

    record LoggedIn(Account account) implements LoginResult {
        public LoggedIn {
            Objects.requireNonNull(account, "account");
        }
    }

    record Wrong(int attemptsLeft) implements LoginResult {}

    record TooManyAttempts() implements LoginResult {}

    record Banned(Duration lasts) implements LoginResult {
        public Banned {
            Objects.requireNonNull(lasts, "lasts");
        }
    }

    record Locked(Duration left) implements LoginResult {
        public Locked {
            Objects.requireNonNull(left, "left");
        }
    }

    record MustReplace(PasswordVerdict why) implements LoginResult {
        public MustReplace {
            Objects.requireNonNull(why, "why");
        }
    }

    record CodeNeeded() implements LoginResult {}

    record CaptchaNeeded() implements LoginResult {}

    record Closed() implements LoginResult {}

    record NotRegistered() implements LoginResult {}

    record AlreadyLoggedIn() implements LoginResult {}

    record Gone() implements LoginResult {}

    record Refused(String reason) implements LoginResult {
        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
