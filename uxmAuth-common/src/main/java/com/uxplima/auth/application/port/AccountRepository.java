package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.PlayerName;
import org.jspecify.annotations.Nullable;

public interface AccountRepository {

    Optional<Account> findByName(PlayerName name);

    Optional<Account> findById(UUID id);

    Insert insert(Account account);

    void update(Account account);

    void markVerified(UUID id);

    void recordLogin(UUID id, Instant at, String address);

    boolean replacePassword(UUID id, @Nullable PasswordHash expected, PasswordHash fresh);

    int countRegisteredFrom(String address, Instant since);

    Optional<Account> findByPremiumId(UUID premiumId);

    Insert rename(UUID id, PlayerName to, Instant at);

    Optional<PlayerName> renamedFrom(PlayerName old);

    Optional<Renamed> untoldRename(UUID id);

    void markRenameTold(UUID id);

    void delete(UUID id);

    default boolean deleteIfInactive(UUID id, Instant before) {
        Objects.requireNonNull(before, "before");
        Optional<Account> idle = findById(id)
                .filter(account -> Objects.requireNonNullElse(account.lastLoginAt(), account.registeredAt())
                        .isBefore(before));
        idle.ifPresent(account -> delete(account.id()));
        return idle.isPresent();
    }

    void moveId(UUID from, UUID to);

    boolean closed(UUID id);

    record Renamed(PlayerName from, PlayerName to) {
        public Renamed {
            Objects.requireNonNull(from, "from");
            Objects.requireNonNull(to, "to");
        }
    }

    sealed interface Insert permits Inserted, NameTaken {}

    record Inserted() implements Insert {}

    record NameTaken(PlayerName stored) implements Insert {
        public NameTaken {
            Objects.requireNonNull(stored, "stored");
        }
    }
}
