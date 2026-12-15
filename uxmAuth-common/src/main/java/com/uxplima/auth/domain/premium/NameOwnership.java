package com.uxplima.auth.domain.premium;

import java.util.Objects;
import java.util.function.Supplier;

public final class NameOwnership {

    private final NameRule rule;
    private final WhenUnknown whenUnknown;
    private final HostPatterns premiumHosts;
    private final HostPatterns crackedHosts;
    private final boolean passwordFallback;

    public NameOwnership(NameRule rule, WhenUnknown whenUnknown, HostPatterns premiumHosts, HostPatterns crackedHosts) {
        this(rule, whenUnknown, premiumHosts, crackedHosts, true);
    }

    public NameOwnership(
            NameRule rule,
            WhenUnknown whenUnknown,
            HostPatterns premiumHosts,
            HostPatterns crackedHosts,
            boolean passwordFallback) {
        this.passwordFallback = passwordFallback;
        this.rule = Objects.requireNonNull(rule, "rule");
        this.whenUnknown = Objects.requireNonNull(whenUnknown, "whenUnknown");
        this.premiumHosts = Objects.requireNonNull(premiumHosts, "premiumHosts");
        this.crackedHosts = Objects.requireNonNull(crackedHosts, "crackedHosts");
    }

    public Decision decide(Arrival arrival, Supplier<PremiumAnswer> lookup) {
        Objects.requireNonNull(arrival, "arrival");
        Objects.requireNonNull(lookup, "lookup");
        if (arrival.holder() == Holder.BEDROCK) {
            return new Decision.Cracked(false, false);
        }
        if (rule == NameRule.DOMAIN) {
            return throughThePremiumAddress(arrival) ? domain(arrival) : new Decision.Cracked(false, false, true);
        }
        if (arrival.otherCase()) {
            return otherCase(arrival, lookup);
        }
        if (arrival.holder() == Holder.PREMIUM_WITH_PASSWORD && passwordFallback) {
            return arrival.failedBefore() ? new Decision.Cracked(false, true) : new Decision.Handshake();
        }
        if (arrival.holder() == Holder.PREMIUM || arrival.holder() == Holder.PREMIUM_WITH_PASSWORD) {
            return refusedAfterFailure(arrival, Refusal.PAID_NAME);
        }
        return switch (rule) {
            case AUTOMATIC -> automatic(arrival, lookup);
            case OPT_IN -> optIn(arrival);
            case STRICT -> strict(arrival, lookup);
            case DOMAIN -> throw new IllegalStateException("the domain rule was decided above");
        };
    }

    private Decision automatic(Arrival arrival, Supplier<PremiumAnswer> lookup) {
        return switch (arrival.holder()) {
            case CRACKED -> asked(arrival);
            case NOBODY, CRACKED_UNVERIFIED, PREMIUM, PREMIUM_WITH_PASSWORD, BEDROCK ->
                arrival.failedBefore() ? afterFailure(arrival, lookup) : fromTheWeb(lookup.get(), arrival);
        };
    }

    private Decision afterFailure(Arrival arrival, Supplier<PremiumAnswer> lookup) {
        if (arrival.holder() == Holder.NOBODY && misspelled(lookup.get(), arrival)) {
            return new Decision.Refuse(Refusal.PAID_SPELLING);
        }
        return new Decision.Cracked(false, true);
    }

    private static Decision optIn(Arrival arrival) {
        return switch (arrival.holder()) {
            case NOBODY -> new Decision.Cracked(false, false);
            case CRACKED, CRACKED_UNVERIFIED, PREMIUM, PREMIUM_WITH_PASSWORD, BEDROCK -> asked(arrival);
        };
    }

    private Decision strict(Arrival arrival, Supplier<PremiumAnswer> lookup) {
        PremiumAnswer answer = lookup.get();
        if (answer instanceof PremiumAnswer.Unknown
                && arrival.holder() != Holder.CRACKED
                && whenUnknown != WhenUnknown.PREMIUM) {
            return new Decision.Refuse(Refusal.LOOKUP_FAILED);
        }
        Decision web = fromTheWeb(answer, arrival);
        if (web instanceof Decision.Handshake) {
            return refusedAfterFailure(arrival, Refusal.PAID_NAME);
        }
        return web;
    }

    private static Decision domain(Arrival arrival) {
        return refusedAfterFailure(arrival, Refusal.PREMIUM_ADDRESS);
    }

    private static Decision refusedAfterFailure(Arrival arrival, Refusal why) {
        return arrival.failedBefore() && !arrival.shared() ? new Decision.Refuse(why) : new Decision.Handshake();
    }

    private boolean throughThePremiumAddress(Arrival arrival) {
        return premiumHosts.matches(arrival.host()) && !crackedHosts.matches(arrival.host());
    }

    private static Decision asked(Arrival arrival) {
        if (arrival.asked() && !arrival.failedBefore()) {
            return new Decision.Handshake();
        }
        return new Decision.Cracked(false, arrival.failedBefore());
    }

    private static Decision otherCase(Arrival arrival, Supplier<PremiumAnswer> lookup) {
        if (arrival.failedBefore()) {
            return new Decision.Cracked(false, true);
        }
        return lookup.get() instanceof PremiumAnswer.Premium paid
                        && paid.exactName().equals(arrival.typed())
                ? new Decision.Handshake()
                : new Decision.Cracked(false, false);
    }

    private static boolean misspelled(PremiumAnswer answer, Arrival arrival) {
        return answer instanceof PremiumAnswer.Premium paid && !paid.exactName().equals(arrival.typed());
    }

    private Decision misspelledName(Arrival arrival) {
        if (rule == NameRule.STRICT || arrival.holder() == Holder.NOBODY) {
            return new Decision.Refuse(Refusal.PAID_SPELLING);
        }
        return new Decision.Cracked(false, false);
    }

    private Decision fromTheWeb(PremiumAnswer answer, Arrival arrival) {
        if (misspelled(answer, arrival)) {
            return misspelledName(arrival);
        }
        return switch (answer) {
            case PremiumAnswer.Premium premium -> new Decision.Handshake();
            case PremiumAnswer.Cracked cracked -> new Decision.Cracked(false, false);
            case PremiumAnswer.Unknown unknown ->
                switch (whenUnknown) {
                    case CRACKED -> new Decision.Cracked(true, false);
                    case PREMIUM -> new Decision.Handshake();
                    case REFUSE -> new Decision.Refuse(Refusal.LOOKUP_FAILED);
                };
        };
    }
}
