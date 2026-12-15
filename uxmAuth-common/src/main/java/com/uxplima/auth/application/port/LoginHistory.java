package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.uxplima.auth.domain.state.AuthMethod;

public interface LoginHistory {

    record Entry(Instant at, String address, AuthMethod method) {
        public Entry {
            Objects.requireNonNull(at, "at");
            Objects.requireNonNull(address, "address");
            Objects.requireNonNull(method, "method");
        }
    }

    void record(UUID account, Entry entry);

    List<Entry> recent(UUID account, int limit);

    int count(UUID account);

    List<UUID> accountsOn(String address, int limit);

    int prune(Instant before);
}
