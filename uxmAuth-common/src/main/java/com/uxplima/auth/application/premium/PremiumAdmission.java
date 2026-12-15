package com.uxplima.auth.application.premium;

import java.util.Objects;

import com.uxplima.auth.domain.premium.Refusal;
import com.uxplima.auth.domain.state.AuthState;

public sealed interface PremiumAdmission {

    record In(AuthState.Authenticated state) implements PremiumAdmission {
        public In {
            Objects.requireNonNull(state, "state");
        }
    }

    record Refused(Refusal why) implements PremiumAdmission {
        public Refused {
            Objects.requireNonNull(why, "why");
        }
    }
}
