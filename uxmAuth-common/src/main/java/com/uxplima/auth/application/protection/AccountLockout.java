package com.uxplima.auth.application.protection;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.port.AccountTallies;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.protection.AddressKey;
import com.uxplima.auth.domain.protection.AddressTally;
import com.uxplima.auth.domain.protection.BanSteps;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class AccountLockout implements LogIn.Lockout {

    private final AccountTallies tallies;
    private final Supplier<BanSteps> steps;
    private final Supplier<SharedAddresses> shared;
    private final Supplier<Instant> clock;

    public AccountLockout(
            AccountTallies tallies,
            Supplier<BanSteps> steps,
            Supplier<SharedAddresses> shared,
            Supplier<Instant> clock) {
        this.tallies = Objects.requireNonNull(tallies, "tallies");
        this.steps = Objects.requireNonNull(steps, "steps");
        this.shared = Objects.requireNonNull(shared, "shared");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public Try take(Account account, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        return take(account.id(), !ownersAddress(account, address, host));
    }

    @Override
    public Try take(UUID account) {
        return take(Objects.requireNonNull(account, "account"), true);
    }

    private Try take(UUID account, boolean held) {
        Instant now = clock.get().truncatedTo(ChronoUnit.MILLIS);
        if (held) {
            Optional<AddressTally> before = tallies.find(account).filter(tally -> tally.bannedAt(now));
            if (before.isPresent()) {
                return new Try.Refused(before.get().leftAt(now));
            }
        }
        BanSteps rules = steps.get();
        AtomicReference<AddressTally> before = new AtomicReference<>();
        AddressTally after = tallies.change(account, tally -> {
            before.set(tally);
            return held && tally.bannedAt(now) ? tally : tally.failedAt(now, rules);
        });
        AddressTally was = Objects.requireNonNull(before.get(), "before");
        if (after.equals(was) && was.bannedAt(now)) {
            return new Try.Refused(was.leftAt(now));
        }
        return new Try.Taken(account, was, after, now);
    }

    @Override
    public void right(Try.Taken taken) {
        Objects.requireNonNull(taken, "taken");
        tallies.change(taken.account(), now -> now.equals(taken.after()) ? taken.before() : now);
    }

    @Override
    public void passed(UUID account) {
        tallies.clear(Objects.requireNonNull(account, "account"));
    }

    private boolean ownersAddress(Account account, String address, String host) {
        String last = account.lastAddress();
        return last != null
                && AddressKey.isAddress(address)
                && !shared.get().through(address, host)
                && AddressKey.of(address).equals(AddressKey.of(last));
    }
}
