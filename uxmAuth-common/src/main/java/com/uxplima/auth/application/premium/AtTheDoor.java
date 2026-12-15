package com.uxplima.auth.application.premium;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Disputes;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.NameVerdict;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.Arrival;
import com.uxplima.auth.domain.premium.Decision;
import com.uxplima.auth.domain.premium.Holder;
import com.uxplima.auth.domain.premium.NameOwnership;
import com.uxplima.auth.domain.premium.PremiumAnswer;
import com.uxplima.auth.domain.premium.Refusal;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class AtTheDoor {

    private final AccountRepository accounts;
    private final Supplier<NamePolicy> names;
    private final PremiumLookup lookup;
    private final Supplier<NameOwnership> ownership;
    private final NameMemory failed;
    private final NameMemory claims;
    private final NameMemory ownerClaims;
    private final Disputes disputes;
    private final Supplier<SharedAddresses> shared;
    private final LookupBudget budget;

    public AtTheDoor(
            AccountRepository accounts,
            Supplier<NamePolicy> names,
            PremiumLookup lookup,
            Supplier<NameOwnership> ownership,
            NameMemory failed,
            NameMemory claims,
            NameMemory ownerClaims,
            Disputes disputes) {
        this(
                accounts,
                names,
                lookup,
                ownership,
                failed,
                claims,
                ownerClaims,
                disputes,
                SharedAddresses::none,
                LookupBudget.unlimited());
    }

    public AtTheDoor(
            AccountRepository accounts,
            Supplier<NamePolicy> names,
            PremiumLookup lookup,
            Supplier<NameOwnership> ownership,
            NameMemory failed,
            NameMemory claims,
            NameMemory ownerClaims,
            Disputes disputes,
            Supplier<SharedAddresses> shared,
            LookupBudget budget) {
        this.shared = Objects.requireNonNull(shared, "shared");
        this.budget = Objects.requireNonNull(budget, "budget");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.names = Objects.requireNonNull(names, "names");
        this.lookup = Objects.requireNonNull(lookup, "lookup");
        this.ownership = Objects.requireNonNull(ownership, "ownership");
        this.failed = Objects.requireNonNull(failed, "failed");
        this.claims = Objects.requireNonNull(claims, "claims");
        this.ownerClaims = Objects.requireNonNull(ownerClaims, "ownerClaims");
        this.disputes = Objects.requireNonNull(disputes, "disputes");
    }

    public Decision decide(String raw, String address, String host) {
        Objects.requireNonNull(raw, "raw");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        if (!(names.get().check(raw) instanceof NameVerdict.Accepted accepted)) {
            return new Decision.Cracked(false, false);
        }
        PlayerName name = accepted.name();
        if (disputes.of(name).filter(dispute -> !dispute.kept()).isPresent()) {
            return new Decision.Refuse(Refusal.NAME_DISPUTED);
        }
        Optional<Account> account = accounts.findByName(name);
        boolean otherCase = account.isPresent() && !account.get().name().value().equals(raw);
        boolean throughAFilter = shared.get().through(address, host);
        boolean claimed = !throughAFilter && claims.holds(address, name);
        boolean asked = claimed || (!throughAFilter && ownerClaims.holds(address, name));
        Holder holder = holder(account);
        AtomicReference<PremiumAnswer> answered = new AtomicReference<>();
        Arrival arrival = new Arrival(raw, holder, otherCase, asked, failed.holds(address, name), throughAFilter, host);
        Decision decision = ownership.get().decide(arrival, () -> {
            PremiumAnswer answer = lookup.known(name)
                    .orElseGet(() ->
                            throughAFilter || budget.take(address) ? lookup.lookup(name) : new PremiumAnswer.Unknown());
            answered.set(answer);
            return answer;
        });
        if (claimed && decision instanceof Decision.Handshake) {
            claims.forget(address, name);
        }
        if (decision instanceof Decision.Refuse refuse && refuse.why() != Refusal.LOOKUP_FAILED) {
            failed.forget(address, name);
        }
        if (holder == Holder.CRACKED_UNVERIFIED
                && decision instanceof Decision.Cracked
                && answered.get() != null
                && !(answered.get() instanceof PremiumAnswer.Unknown)) {
            account.ifPresent(found -> accounts.markVerified(found.id()));
        }
        return decision;
    }

    public boolean claim(String address, PlayerName name) {
        if (sharedAddress(address)) {
            return false;
        }
        claims.remember(address, name);
        return true;
    }

    public boolean ownerAsks(String address, PlayerName name) {
        if (sharedAddress(address)) {
            return false;
        }
        ownerClaims.remember(address, name);
        return true;
    }

    public boolean ownerAsked(String address, PlayerName name) {
        boolean asked = ownerClaims.holds(address, name) && !sharedAddress(address);
        ownerClaims.forget(address, name);
        return asked;
    }

    private boolean sharedAddress(String address) {
        return shared.get().through(address, "");
    }

    public void failed(String address, PlayerName name) {
        failed.remember(address, name);
        accounts.findByName(name).filter(Account::unverified).ifPresent(found -> accounts.markVerified(found.id()));
    }

    public void passed(String address, PlayerName name) {
        failed.forget(address, name);
    }

    private static Holder holder(Optional<Account> account) {
        if (account.isEmpty()) {
            return Holder.NOBODY;
        }
        return switch (account.get().kind()) {
            case PREMIUM -> account.get().password() == null ? Holder.PREMIUM : Holder.PREMIUM_WITH_PASSWORD;
            case BEDROCK -> Holder.BEDROCK;
            case CRACKED -> account.get().unverified() ? Holder.CRACKED_UNVERIFIED : Holder.CRACKED;
        };
    }
}
