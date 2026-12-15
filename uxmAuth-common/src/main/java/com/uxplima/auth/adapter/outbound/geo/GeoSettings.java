package com.uxplima.auth.adapter.outbound.geo;

import java.time.Duration;
import java.util.Objects;

import com.uxplima.auth.application.protection.CountryRule;

public record GeoSettings(CountryRule.Settings rule, Licence licence, Duration refresh) {
    public GeoSettings {
        Objects.requireNonNull(rule, "rule");
        Objects.requireNonNull(licence, "licence");
        Objects.requireNonNull(refresh, "refresh");
        if (refresh.isNegative() || refresh.isZero()) {
            throw new IllegalArgumentException("The refresh must be longer than nothing");
        }
    }

    public record Licence(String accountId, String key) {
        public Licence {
            accountId = Objects.requireNonNull(accountId, "accountId").strip();
            key = Objects.requireNonNull(key, "key").strip();
        }

        public boolean present() {
            return !accountId.isEmpty() && !key.isEmpty();
        }

        @Override
        public String toString() {
            return present() ? "Licence[set]" : "Licence[none]";
        }
    }
}
