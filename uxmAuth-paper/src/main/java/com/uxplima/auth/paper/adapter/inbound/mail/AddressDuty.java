package com.uxplima.auth.paper.adapter.inbound.mail;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.command.Replies;
import com.uxplima.auth.paper.adapter.inbound.factor.OwedSetups;
import com.uxplima.auth.paper.adapter.inbound.hold.Door;
import com.uxplima.uxmlib.text.message.Messages;

public final class AddressDuty implements Door.Duty, Listener {

    private final OwedSetups owed;
    private final BooleanSupplier required;
    private final Predicate<UUID> hasAddress;
    private final Consumer<Player> ask;
    private final HashingLane lane;
    private final Replies replies;
    private final Messages messages;

    public AddressDuty(
            OwedSetups owed,
            BooleanSupplier required,
            Predicate<UUID> hasAddress,
            Consumer<Player> ask,
            HashingLane lane,
            Replies replies,
            Messages messages) {
        this.owed = Objects.requireNonNull(owed, "owed");
        this.required = Objects.requireNonNull(required, "required");
        this.hasAddress = Objects.requireNonNull(hasAddress, "hasAddress");
        this.ask = Objects.requireNonNull(ask, "ask");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.replies = Objects.requireNonNull(replies, "replies");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public boolean owes(Player player) {
        Objects.requireNonNull(player, "player");
        return required.getAsBoolean();
    }

    @Override
    public void hold(Player player, AuthState.Authenticated in, Runnable proceed) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(proceed, "proceed");
        if (Objects.requireNonNull(in, "in").account().kind() != AccountKind.CRACKED) {
            proceed.run();
            return;
        }
        owed.hold(player, in, proceed);
        UUID account = in.account().id();
        CompletableFuture<Void> unused =
                replies.on(player, lane.submit(() -> hasAddress.test(account)), linked -> checked(player, linked));
    }

    private void checked(Player player, boolean linked) {
        if (linked) {
            owed.release(player);
            return;
        }
        messages.send(player, Keys.EMAIL_REQUIRED);
        ask.accept(player);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        owed.forget(event.getPlayer().getUniqueId());
    }
}
