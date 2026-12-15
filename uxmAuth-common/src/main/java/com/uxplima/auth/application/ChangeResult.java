package com.uxplima.auth.application;

import java.time.Duration;
import java.util.Objects;

import com.uxplima.auth.domain.password.PasswordVerdict;

public sealed interface ChangeResult {

    record Changed() implements ChangeResult {}

    record Replaced() implements ChangeResult {}

    record WrongOld() implements ChangeResult {}

    record Banned(Duration lasts) implements ChangeResult {
        public Banned {
            Objects.requireNonNull(lasts, "lasts");
        }
    }

    record Locked(Duration left) implements ChangeResult {
        public Locked {
            Objects.requireNonNull(left, "left");
        }
    }

    record Rejected(PasswordVerdict verdict) implements ChangeResult {
        public Rejected {
            Objects.requireNonNull(verdict, "verdict");
        }
    }

    record NotLoggedIn() implements ChangeResult {}

    record ChangedElsewhere() implements ChangeResult {}

    record Gone() implements ChangeResult {}
}
