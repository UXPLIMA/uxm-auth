package com.uxplima.auth.application.premium;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.name.PlayerName;

public final class Moves {

    private final AccountRepository accounts;

    public Moves(AccountRepository accounts) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
    }

    public Optional<PlayerName> movedTo(PlayerName old) {
        return accounts.renamedFrom(Objects.requireNonNull(old, "old"));
    }

    public Optional<AccountRepository.Renamed> untold(UUID id) {
        return accounts.untoldRename(Objects.requireNonNull(id, "id"));
    }

    public void told(UUID id) {
        accounts.markRenameTold(Objects.requireNonNull(id, "id"));
    }
}
