package com.uxplima.auth.application;

import java.util.Objects;

import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.password.PasswordVerdict;

public sealed interface RegisterResult {

    record Created(Account account) implements RegisterResult {
        public Created {
            Objects.requireNonNull(account, "account");
        }
    }

    record Mismatch() implements RegisterResult {}

    record Rejected(PasswordVerdict verdict) implements RegisterResult {
        public Rejected {
            Objects.requireNonNull(verdict, "verdict");
        }
    }

    record NameTaken(PlayerName stored) implements RegisterResult {
        public NameTaken {
            Objects.requireNonNull(stored, "stored");
        }
    }

    record TooManyAccounts() implements RegisterResult {}

    record CaptchaNeeded() implements RegisterResult {}

    record AlreadyRegistered() implements RegisterResult {}

    record Gone() implements RegisterResult {}

    record Refused(String reason) implements RegisterResult {
        public Refused {
            Objects.requireNonNull(reason, "reason");
        }
    }
}
