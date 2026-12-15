package com.uxplima.auth.handshake;

import java.util.Objects;

import com.uxplima.auth.domain.premium.Decision;

public sealed interface HelloOutcome {

    record Proved() implements HelloOutcome {}

    record NotProved() implements HelloOutcome {}

    record Decided(Decision decision) implements HelloOutcome {
        public Decided {
            Objects.requireNonNull(decision, "decision");
        }
    }
}
