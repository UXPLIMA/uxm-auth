package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import com.uxplima.auth.domain.account.Account;
import com.velocitypowered.api.proxy.Player;

public final class Vouching {

    @FunctionalInterface
    public interface Asked {
        boolean vouched(Player player, UUID account, String name);
    }

    public static final Vouching NONE =
            new Vouching((player, account, name) -> false, account -> false, (account, address) -> {});

    private final Asked asked;
    private final Predicate<UUID> closed;
    private final BiConsumer<UUID, String> record;

    public Vouching(Asked asked, Predicate<UUID> closed, BiConsumer<UUID, String> record) {
        this.asked = Objects.requireNonNull(asked, "asked");
        this.closed = Objects.requireNonNull(closed, "closed");
        this.record = Objects.requireNonNull(record, "record");
    }

    boolean vouches(Player player, Account account) {
        return asked.vouched(player, account.id(), account.name().value()) && !closed.test(account.id());
    }

    void letIn(Account account, String address) {
        record.accept(account.id(), address);
    }
}
