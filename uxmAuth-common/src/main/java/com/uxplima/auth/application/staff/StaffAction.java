package com.uxplima.auth.application.staff;

import java.util.Arrays;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public enum StaffAction {
    FORCE_LOGIN("forcelogin", true),
    FORCE_REGISTER("forceregister", false),
    UNREGISTER("unregister", true),
    SET_PASSWORD("setpassword", true),
    DISABLE_2FA("disable2fa", true),
    MARK_PREMIUM("markpremium", true),
    MARK_CRACKED("markcracked", true),
    UNBAN("unban", false),
    RESOLVE("resolve", true);

    private final String key;
    private final boolean destructive;

    StaffAction(String key, boolean destructive) {
        this.key = key;
        this.destructive = destructive;
    }

    public String key() {
        return key;
    }

    public boolean destructive() {
        return destructive;
    }

    public static Optional<StaffAction> named(String key) {
        String wanted = Objects.requireNonNull(key, "key").strip().toLowerCase(Locale.ROOT);
        return Arrays.stream(values())
                .filter(action -> action.key.equals(wanted))
                .findFirst();
    }
}
