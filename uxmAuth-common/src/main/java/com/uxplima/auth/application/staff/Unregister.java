package com.uxplima.auth.application.staff;

import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.AuthEvents;
import com.uxplima.auth.application.port.NetworkEvents;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.network.Bulletin;

public final class Unregister {

    public enum Removed {
        REMOVED,
        UNKNOWN
    }

    private final AccountRepository accounts;
    private final NetworkEvents events;
    private final AuthEvents listeners;

    public Unregister(AccountRepository accounts, NetworkEvents events) {
        this(accounts, events, AuthEvents.NONE);
    }

    public Unregister(AccountRepository accounts, NetworkEvents events, AuthEvents listeners) {
        this.listeners = Objects.requireNonNull(listeners, "listeners");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.events = Objects.requireNonNull(events, "events");
    }

    public Removed remove(PlayerName name) {
        return remove(name, Bulletin.By.STAFF);
    }

    public Removed remove(PlayerName name, Bulletin.By by) {
        Objects.requireNonNull(by, "by");
        Optional<Account> account = accounts.findByName(Objects.requireNonNull(name, "name"));
        if (account.isEmpty()) {
            return Removed.UNKNOWN;
        }
        accounts.delete(account.get().id());
        events.publish(new Bulletin.Unregistered(account.get().id(), by));
        listeners.unregistered(account.get().id(), account.get().name());
        return Removed.REMOVED;
    }
}
