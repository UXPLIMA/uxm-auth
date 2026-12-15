package com.uxplima.auth.domain.account;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.PlayerName;
import org.jspecify.annotations.Nullable;

public record Account(
        UUID id,
        PlayerName name,
        AccountKind kind,
        @Nullable UUID premiumId,
        @Nullable PasswordHash password,
        Instant registeredAt,
        String registrationAddress,
        @Nullable Instant lastLoginAt,
        @Nullable String lastAddress,
        boolean unverified) {

    public Account {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(registeredAt, "registeredAt");
        Objects.requireNonNull(registrationAddress, "registrationAddress");
    }

    public Account(
            UUID id,
            PlayerName name,
            AccountKind kind,
            @Nullable UUID premiumId,
            @Nullable PasswordHash password,
            Instant registeredAt,
            String registrationAddress,
            @Nullable Instant lastLoginAt,
            @Nullable String lastAddress) {
        this(id, name, kind, premiumId, password, registeredAt, registrationAddress, lastLoginAt, lastAddress, false);
    }

    public Account asUnverified() {
        return new Account(
                id, name, kind, premiumId, password, registeredAt, registrationAddress, lastLoginAt, lastAddress, true);
    }

    public Account asVerified() {
        return new Account(
                id,
                name,
                kind,
                premiumId,
                password,
                registeredAt,
                registrationAddress,
                lastLoginAt,
                lastAddress,
                false);
    }

    public Account withPassword(PasswordHash fresh) {
        Objects.requireNonNull(fresh, "fresh");
        return new Account(
                id,
                name,
                kind,
                premiumId,
                fresh,
                registeredAt,
                registrationAddress,
                lastLoginAt,
                lastAddress,
                unverified);
    }

    public Account loggedIn(Instant at, String address) {
        Objects.requireNonNull(at, "at");
        Objects.requireNonNull(address, "address");
        return new Account(
                id, name, kind, premiumId, password, registeredAt, registrationAddress, at, address, unverified);
    }
}
