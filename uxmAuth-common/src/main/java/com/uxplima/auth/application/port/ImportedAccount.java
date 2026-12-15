package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

import com.uxplima.auth.domain.hash.LegacyHashes.Read;
import org.jspecify.annotations.Nullable;

public record ImportedAccount(
        String name,
        @Nullable UUID id,
        @Nullable UUID premiumId,
        @Nullable Read password,
        @Nullable String totpSecret,
        @Nullable Instant registeredAt,
        @Nullable Instant lastLogin,
        @Nullable String lastAddress) {

    public ImportedAccount {
        Objects.requireNonNull(name, "name");
    }
}
