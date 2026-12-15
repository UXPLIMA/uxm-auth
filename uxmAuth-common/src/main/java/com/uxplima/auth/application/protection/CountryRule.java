package com.uxplima.auth.application.protection;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.stream.Collectors;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.port.Countries;
import com.uxplima.auth.domain.protection.AddressRanges;

public final class CountryRule implements Admission.Rule {

    public enum Mode {
        OFF,
        ALLOW,
        DENY
    }

    public record Settings(Mode mode, Set<String> list, AddressRanges allowAddresses, boolean unknownAllowed) {
        public Settings {
            Objects.requireNonNull(mode, "mode");
            list = Objects.requireNonNull(list, "list").stream()
                    .map(code -> code.strip().toUpperCase(Locale.ROOT))
                    .collect(Collectors.toUnmodifiableSet());
            Objects.requireNonNull(allowAddresses, "allowAddresses");
        }
    }

    private static final String UNKNOWN = "?";

    private final Countries countries;
    private final Supplier<Settings> settings;
    private final Consumer<String> console;
    private final AtomicBoolean toldNoFile = new AtomicBoolean();

    public CountryRule(Countries countries, Supplier<Settings> settings, Consumer<String> console) {
        this.countries = Objects.requireNonNull(countries, "countries");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.console = Objects.requireNonNull(console, "console");
    }

    @Override
    public Optional<Admission.Refused> check(Admission.Arrival arrival) {
        Objects.requireNonNull(arrival, "arrival");
        Settings now = settings.get();
        if (now.mode() == Mode.OFF || now.allowAddresses().contains(arrival.address())) {
            return Optional.empty();
        }
        if (!countries.ready()) {
            if (toldNoFile.compareAndSet(false, true)) {
                console.accept("protection.countries is on, but there is no GeoLite2-Country.mmdb in the data folder"
                        + " and no licence key to fetch one: every country is let in until there is.");
            }
            return Optional.empty();
        }
        Optional<String> country = countries.of(arrival.address());
        boolean comesIn = country.map(code -> now.list().contains(code) == (now.mode() == Mode.ALLOW))
                .orElse(now.unknownAllowed());
        return comesIn
                ? Optional.empty()
                : Optional.of(new Admission.Refused(Keys.KICK_COUNTRY, Map.of("country", country.orElse(UNKNOWN))));
    }
}
