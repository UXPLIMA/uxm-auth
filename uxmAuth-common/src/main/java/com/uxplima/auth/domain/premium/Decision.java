package com.uxplima.auth.domain.premium;

import java.util.Objects;

public sealed interface Decision {

    record Handshake() implements Decision {}

    record Cracked(boolean unverified, boolean explain, boolean marked) implements Decision {

        public Cracked(boolean unverified, boolean explain) {
            this(unverified, explain, false);
        }
    }

    record Refuse(Refusal why) implements Decision {
        public Refuse {
            Objects.requireNonNull(why, "why");
        }
    }
}
