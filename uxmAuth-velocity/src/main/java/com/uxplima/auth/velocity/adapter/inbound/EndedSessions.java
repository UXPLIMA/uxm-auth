package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Objects;
import java.util.function.Consumer;

import com.uxplima.auth.domain.network.Bulletin;

public final class EndedSessions implements Consumer<Bulletin> {

    private final ProxySessions sessions;

    public EndedSessions(ProxySessions sessions) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
    }

    @Override
    public void accept(Bulletin bulletin) {
        switch (Objects.requireNonNull(bulletin, "bulletin")) {
            case Bulletin.SessionsEnded ended -> {
                if (ended.keep().isEmpty() || !ended.keep().equals(sessions.visit(ended.account()))) {
                    sessions.loggedOut(ended.account());
                }
            }
            case Bulletin.LetIn letIn -> {}
            case Bulletin.Alert alert -> {}
            case Bulletin.Unregistered removed -> {}
            case Bulletin.Rejoin rejoin -> {}
        }
    }
}
