package com.uxplima.auth.domain.premium;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;

public enum UuidScheme {
    KEEP_FIRST {
        @Override
        public UUID idFor(PlayerName name, Optional<UUID> mojangId, Optional<Account> existing) {
            return existing.map(Account::id).or(() -> mojangId).orElseGet(() -> offline(name));
        }
    },

    OFFLINE {
        @Override
        public UUID idFor(PlayerName name, Optional<UUID> mojangId, Optional<Account> existing) {
            return existing.map(Account::id).orElseGet(() -> offline(name));
        }
    },

    MOJANG {
        @Override
        public UUID idFor(PlayerName name, Optional<UUID> mojangId, Optional<Account> existing) {
            return mojangId.or(() -> existing.map(Account::id)).orElseGet(() -> offline(name));
        }
    },

    RANDOM {
        @Override
        public UUID idFor(PlayerName name, Optional<UUID> mojangId, Optional<Account> existing) {
            return existing.map(Account::id).orElseGet(UUID::randomUUID);
        }
    };

    public abstract UUID idFor(PlayerName name, Optional<UUID> mojangId, Optional<Account> existing);

    public String key() {
        return name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    public static UUID offline(PlayerName name) {
        return UUID.nameUUIDFromBytes(("OfflinePlayer:" + name.value()).getBytes(StandardCharsets.UTF_8));
    }
}
