package com.uxplima.auth.domain.protection;

import java.util.List;
import java.util.Objects;

import com.uxplima.auth.domain.premium.HostPatterns;

public record SharedAddresses(HostPatterns hosts, AddressRanges sources) {
    public SharedAddresses {
        Objects.requireNonNull(hosts, "hosts");
        Objects.requireNonNull(sources, "sources");
    }

    public static SharedAddresses none() {
        return new SharedAddresses(new HostPatterns(List.of()), new AddressRanges(List.of()));
    }

    public boolean through(String address, String host) {
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        return sources.contains(address);
    }

    public boolean unproven() {
        return !hosts.isEmpty() && sources.written().isEmpty();
    }

    public boolean hostsNarrowNothing() {
        return !hosts.isEmpty() && !sources.written().isEmpty();
    }
}
