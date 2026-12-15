package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import org.bukkit.entity.Player;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.auth.paper.adapter.inbound.hold.DialogWaits;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class RemovedAccounts implements Consumer<Bulletin> {

    private final Function<UUID, @Nullable Player> online;
    private final DialogWaits dialogs;
    private final Scheduler scheduler;
    private final Messages messages;

    public RemovedAccounts(
            Function<UUID, @Nullable Player> online, DialogWaits dialogs, Scheduler scheduler, Messages messages) {
        this.dialogs = Objects.requireNonNull(dialogs, "dialogs");
        this.online = Objects.requireNonNull(online, "online");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public void accept(Bulletin bulletin) {
        switch (Objects.requireNonNull(bulletin, "bulletin")) {
            case Bulletin.Unregistered removed ->
                sendAway(
                        removed.account(),
                        removed.by() == Bulletin.By.OWNER ? Keys.ACCOUNT_DELETED_KICK : Keys.STAFF_REMOVED_KICK);
            case Bulletin.Rejoin rejoin ->
                sendAway(
                        rejoin.account(),
                        rejoin.by() == Bulletin.By.OWNER ? Keys.ACCOUNT_CRACKED_KICK : Keys.STAFF_REJOIN_KICK);
            case Bulletin.SessionsEnded ended -> {}
            case Bulletin.LetIn letIn -> {}
            case Bulletin.Alert alert -> {}
        }
    }

    private void sendAway(UUID account, Keys reason) {
        Player player = online.apply(account);
        if (player != null) {
            scheduler.entity(player, () -> player.kick(messages.render(player, reason)));
        } else {
            dialogs.sendAway(account, reason);
        }
    }
}
