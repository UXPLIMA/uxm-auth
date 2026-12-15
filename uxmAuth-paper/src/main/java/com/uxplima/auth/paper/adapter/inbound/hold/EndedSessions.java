package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;

import org.bukkit.entity.Player;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.application.LogOut;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.network.Bulletin;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class EndedSessions implements Consumer<Bulletin> {

    private final Function<UUID, @Nullable Player> online;
    private final DialogWaits dialogs;
    private final Sessions sessions;
    private final Scheduler scheduler;
    private final LogOut logOut;
    private final Door door;
    private final MomentRunner moments;
    private final Messages messages;

    public EndedSessions(
            Function<UUID, @Nullable Player> online,
            DialogWaits dialogs,
            Sessions sessions,
            Scheduler scheduler,
            LogOut logOut,
            Door door,
            MomentRunner moments,
            Messages messages) {
        this.online = Objects.requireNonNull(online, "online");
        this.dialogs = Objects.requireNonNull(dialogs, "dialogs");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.logOut = Objects.requireNonNull(logOut, "logOut");
        this.door = Objects.requireNonNull(door, "door");
        this.moments = Objects.requireNonNull(moments, "moments");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public void accept(Bulletin bulletin) {
        switch (Objects.requireNonNull(bulletin, "bulletin")) {
            case Bulletin.SessionsEnded ended -> {
                Player player = online.apply(ended.account());
                if (player != null) {
                    scheduler.entity(player, () -> endUnlessKept(player, ended.keep()));
                } else {
                    endAtTheDialog(ended.account(), ended.keep());
                }
            }
            case Bulletin.LetIn letIn -> {}
            case Bulletin.Alert alert -> {}
            case Bulletin.Unregistered removed -> {}
            case Bulletin.Rejoin rejoin -> {}
        }
    }

    private void endUnlessKept(Player player, Optional<String> keep) {
        Optional<String> visit = sessions.held(player.getUniqueId()).map(Sessions.Held::visit);
        if (!keep.equals(visit)) {
            end(player);
        }
    }

    private void endAtTheDialog(UUID connection, Optional<String> keep) {
        if (dialogs.address(connection).isEmpty()
                || keep.equals(sessions.held(connection).map(Sessions.Held::visit))) {
            return;
        }
        if (logOut.end(connection) != LogOut.Ended.UNTOUCHED) {
            dialogs.sendAway(connection, Keys.LOGOUT_SESSIONS_ENDED);
        }
    }

    private void end(Player player) {
        switch (logOut.end(player.getUniqueId())) {
            case UNTOUCHED -> {}
            case NO_PASSWORD -> player.kick(messages.render(player, Keys.LOGOUT_SESSIONS_ENDED));
            case LOGGED_OUT -> {
                door.hold(player);
                messages.send(player, Keys.LOGOUT_SESSIONS_ENDED);
                moments.fire(player, AuthSettings.Moment.LOGGED_OUT);
            }
            case BACK_TO_PASSWORD -> {
                door.hold(player);
                messages.send(player, Keys.LOGOUT_SESSIONS_ENDED);
            }
        }
    }
}
