package com.uxplima.auth.domain.hash;

import java.util.Objects;

public sealed interface Verification {

    record Wrong() implements Verification {}

    record Right() implements Verification {}

    record RightButRehash(PasswordHash fresh) implements Verification {
        public RightButRehash {
            Objects.requireNonNull(fresh, "fresh");
        }
    }
}
