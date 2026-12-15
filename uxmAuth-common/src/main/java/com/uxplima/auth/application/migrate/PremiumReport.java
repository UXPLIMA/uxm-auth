package com.uxplima.auth.application.migrate;

import java.util.Objects;

public record PremiumReport(
        String key,
        boolean alreadyDone,
        int marked,
        int already,
        int unknownNames,
        int taken,
        int notOwner,
        int unanswered,
        int refusedNames) {

    public PremiumReport {
        Objects.requireNonNull(key, "key");
    }

    static PremiumReport done(String key) {
        return new PremiumReport(key, true, 0, 0, 0, 0, 0, 0, 0);
    }
}
