package com.uxplima.auth.api;

import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import org.jspecify.annotations.Nullable;

public final class AuthApiProvider {

    private static final AtomicReference<@Nullable AuthApi> CURRENT = new AtomicReference<>();

    private AuthApiProvider() {}

    public static Optional<AuthApi> get() {
        return Optional.ofNullable(CURRENT.get());
    }

    public static Runnable offer(AuthApi api) {
        Objects.requireNonNull(api, "api");
        CURRENT.set(api);
        return () -> CURRENT.compareAndSet(api, null);
    }
}
