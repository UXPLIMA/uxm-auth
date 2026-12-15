package com.uxplima.auth.adapter.outbound;

import java.util.Objects;

import com.uxplima.auth.domain.premium.NameRule;

public final class PremiumStartLine {

    private PremiumStartLine() {}

    public static String of(NameRule rule, String door) {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(door, "door");
        return rule == NameRule.OPT_IN
                ? "Premium login is ready: Mojang proves at " + door + " only a player who typed /premium."
                : "Premium auto-login is on: paid accounts are proved by Mojang at " + door + ".";
    }
}
