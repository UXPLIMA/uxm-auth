package com.uxplima.auth.application.protection;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.port.AddressTallies;
import com.uxplima.auth.domain.protection.AddressKey;
import com.uxplima.auth.domain.protection.AddressTally;
import com.uxplima.auth.domain.protection.BanSteps;
import com.uxplima.auth.domain.protection.SharedAddresses;

public final class AddressBans {

    public enum Unban {
        LIFTED,
        NOT_BANNED,
        NOT_AN_ADDRESS
    }

    private final AddressTallies tallies;
    private final Supplier<BanSteps> steps;
    private final Supplier<BanSteps> wideSteps;
    private final Supplier<SharedAddresses> shared;
    private final Supplier<Instant> clock;

    public AddressBans(
            AddressTallies tallies,
            Supplier<BanSteps> steps,
            Supplier<BanSteps> wideSteps,
            Supplier<SharedAddresses> shared,
            Supplier<Instant> clock) {
        this.tallies = Objects.requireNonNull(tallies, "tallies");
        this.steps = Objects.requireNonNull(steps, "steps");
        this.wideSteps = Objects.requireNonNull(wideSteps, "wideSteps");
        this.shared = Objects.requireNonNull(shared, "shared");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Optional<Duration> failed(String address, String host) {
        if (!counts(address, host)) {
            return Optional.empty();
        }
        Instant now = clock.get();
        BanSteps rules = steps.get();
        AddressTally after = tallies.change(AddressKey.of(address), tally -> tally.failedAt(now, rules));
        Optional<AddressTally> wide = AddressKey.wide(address).map(key -> {
            BanSteps wider = wideSteps.get();
            return tallies.change(key, tally -> tally.failedAt(now, wider));
        });
        return longest(now, Stream.concat(Stream.of(after), wide.stream()));
    }

    private static Optional<Duration> longest(Instant now, Stream<AddressTally> tallies) {
        return tallies.filter(tally -> tally.bannedAt(now))
                .map(tally -> tally.leftAt(now))
                .max(Duration::compareTo);
    }

    private static Stream<String> keys(String address) {
        return Stream.concat(Stream.of(AddressKey.of(address)), AddressKey.wide(address).stream());
    }

    public boolean counts(String address, String host) {
        Objects.requireNonNull(address, "address");
        return !shared.get().through(address, Objects.requireNonNull(host, "host")) && AddressKey.isAddress(address);
    }

    public Unban unban(String address) {
        if (!AddressKey.isAddress(Objects.requireNonNull(address, "address"))) {
            return Unban.NOT_AN_ADDRESS;
        }
        Instant now = clock.get();
        boolean banned = false;
        for (String key : keys(address).toList()) {
            banned |= tallies.find(key).filter(tally -> tally.bannedAt(now)).isPresent();
            tallies.clear(key);
        }
        return banned ? Unban.LIFTED : Unban.NOT_BANNED;
    }

    public Admission.Rule rule() {
        return arrival -> {
            Instant now = clock.get();
            return longest(now, keys(arrival.address()).flatMap(key -> tallies.find(key).stream()))
                    .map(left -> new Admission.Refused(Keys.KICK_BANNED, Map.of(), left));
        };
    }
}
