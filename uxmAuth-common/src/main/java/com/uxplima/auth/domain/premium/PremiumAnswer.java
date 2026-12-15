package com.uxplima.auth.domain.premium;

import java.util.Objects;
import java.util.UUID;

public sealed interface PremiumAnswer {

    record Premium(UUID mojangId, String exactName) implements PremiumAnswer {
        public Premium {
            Objects.requireNonNull(mojangId, "mojangId");
            Objects.requireNonNull(exactName, "exactName");
        }
    }

    record Cracked() implements PremiumAnswer {}

    record Unknown() implements PremiumAnswer {}
}
