package com.uxplima.auth.domain.network;

import java.time.Instant;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;

public final class Nonces {

    public static final int MOST = 65_536;

    private final Map<String, Instant> seen = new ConcurrentHashMap<>();
    private final int most;

    public Nonces() {
        this(MOST);
    }

    public Nonces(int most) {
        if (most < 1) {
            throw new IllegalArgumentException("a nonce memory keeps at least one, not " + most);
        }
        this.most = most;
    }

    boolean first(String nonce, Instant expires, Instant now) {
        Objects.requireNonNull(nonce, "nonce");
        Objects.requireNonNull(expires, "expires");
        Objects.requireNonNull(now, "now");
        seen.values().removeIf(until -> until.isBefore(now));
        if (seen.size() >= most) {
            return false;
        }
        return seen.putIfAbsent(nonce, expires) == null;
    }
}
