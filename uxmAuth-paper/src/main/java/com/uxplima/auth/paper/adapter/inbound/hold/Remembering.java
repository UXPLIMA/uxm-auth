package com.uxplima.auth.paper.adapter.inbound.hold;

import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.UUID;

import org.bukkit.entity.Player;

import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.protection.Remember;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.uxmlib.scheduler.Scheduler;

public final class Remembering {

    private final Remember remember;
    private final Sessions sessions;
    private final Scheduler scheduler;

    public Remembering(Remember remember, Sessions sessions, Scheduler scheduler) {
        this.remember = Objects.requireNonNull(remember, "remember");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    public void loggedIn(Player player, AuthState.Authenticated in) {
        Objects.requireNonNull(player, "player");
        if (in.method() != AuthMethod.PASSWORD && in.method() != AuthMethod.REGISTERED) {
            return;
        }
        InetSocketAddress from = player.getAddress();
        if (from == null || from.getAddress() == null) {
            return;
        }
        String address = from.getAddress().getHostAddress();
        Sessions.Held held = sessions.held(player.getUniqueId()).orElse(null);
        if (held == null) {
            return;
        }
        UUID connection = player.getUniqueId();
        scheduler.async(() -> {
            if (held.chose()) {
                remember.choose(in.account().id(), true);
            }
            remember.loggedIn(in.account().id(), address, held.host());
            if (!stillHolds(connection, held.generation(), in)) {
                remember.forget(in.account().id());
            }
        });
    }

    private boolean stillHolds(UUID connection, long generation, AuthState.Authenticated in) {
        return sessions.held(connection)
                .filter(now -> now.generation() == generation)
                .map(Sessions.Held::state)
                .filter(AuthState.Authenticated.class::isInstance)
                .map(state -> ((AuthState.Authenticated) state).account().password())
                .filter(password -> Objects.equals(password, in.account().password()))
                .isPresent();
    }
}
