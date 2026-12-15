package com.uxplima.auth.application.staff;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Disputes;
import com.uxplima.auth.application.port.NetworkEvents;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.auth.domain.premium.MarkedName;

public final class ResolveConflict {

    public enum Side {
        PREMIUM,
        CRACKED
    }

    public enum Resolved {
        PREMIUM_TAKES,
        CRACKED_KEEPS,
        NO_DISPUTE
    }

    private final AccountRepository accounts;
    private final Disputes disputes;
    private final Supplier<String> mark;
    private final NetworkEvents events;
    private final Clock clock;

    public ResolveConflict(
            AccountRepository accounts, Disputes disputes, Supplier<String> mark, NetworkEvents events, Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.disputes = Objects.requireNonNull(disputes, "disputes");
        this.mark = Objects.requireNonNull(mark, "mark");
        this.events = Objects.requireNonNull(events, "events");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Resolved resolve(PlayerName name, Side side) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(side, "side");
        if (disputes.of(name).isEmpty()) {
            return Resolved.NO_DISPUTE;
        }
        if (side == Side.CRACKED) {
            Optional<Account> holder = accounts.findByName(name);
            if (holder.isEmpty()) {
                disputes.resolve(name);
                return Resolved.PREMIUM_TAKES;
            }
            disputes.keep(name, holder.get().id());
            return Resolved.CRACKED_KEEPS;
        }
        accounts.findByName(name).ifPresent(this::moveAway);
        disputes.resolve(name);
        return Resolved.PREMIUM_TAKES;
    }

    private void moveAway(Account holder) {
        PlayerName free = MarkedName.freeFor(
                holder.name(),
                mark.get(),
                candidate -> accounts.findByName(candidate).isPresent());
        if (accounts.rename(holder.id(), free, clock.instant()) instanceof AccountRepository.NameTaken) {
            throw new IllegalStateException("the name " + free.value() + " was taken while "
                    + holder.name().value() + " moved to it");
        }
        events.publish(new Bulletin.Rejoin(holder.id()));
    }
}
