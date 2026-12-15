package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Objects;
import java.util.Optional;

import org.bukkit.entity.Player;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.outbound.hold.HoldKeeper;
import org.jspecify.annotations.Nullable;

public final class Door {

    public interface Duty {
        Duty NONE = new Duty() {
            @Override
            public boolean owes(Player player) {
                return false;
            }

            @Override
            public void hold(Player player, AuthState.Authenticated in, Runnable proceed) {
                proceed.run();
            }
        };

        boolean owes(Player player);

        void hold(Player player, AuthState.Authenticated in, Runnable proceed);

        static Duty inTurn(Duty first, Duty second) {
            Objects.requireNonNull(first, "first");
            Objects.requireNonNull(second, "second");
            return new Duty() {
                @Override
                public boolean owes(Player player) {
                    return first.owes(player) || second.owes(player);
                }

                @Override
                public void hold(Player player, AuthState.Authenticated in, Runnable proceed) {
                    Runnable then = () -> {
                        if (second.owes(player)) {
                            second.hold(player, in, proceed);
                        } else {
                            proceed.run();
                        }
                    };
                    if (first.owes(player)) {
                        first.hold(player, in, then);
                    } else {
                        then.run();
                    }
                }
            };
        }
    }

    private final Sessions sessions;
    private final HoldKeeper keeper;
    private final WaitingClock clock;
    private final MomentRunner moments;
    private final Greeter greeter;
    private final ScreenOffer screens;
    private final Welcomes welcomes;
    private final Notices notices;
    private final Reports reports;
    private final Remembering remembering;
    private final LoginRecords records;
    private final Duty duty;

    public Door(
            Sessions sessions,
            HoldKeeper keeper,
            WaitingClock clock,
            MomentRunner moments,
            Greeter greeter,
            ScreenOffer screens,
            Welcomes welcomes,
            Notices notices,
            Reports reports,
            Remembering remembering,
            LoginRecords records,
            Duty duty) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.keeper = Objects.requireNonNull(keeper, "keeper");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.moments = Objects.requireNonNull(moments, "moments");
        this.greeter = Objects.requireNonNull(greeter, "greeter");
        this.screens = Objects.requireNonNull(screens, "screens");
        this.welcomes = Objects.requireNonNull(welcomes, "welcomes");
        this.notices = Objects.requireNonNull(notices, "notices");
        this.reports = Objects.requireNonNull(reports, "reports");
        this.remembering = Objects.requireNonNull(remembering, "remembering");
        this.records = Objects.requireNonNull(records, "records");
        this.duty = Objects.requireNonNull(duty, "duty");
    }

    public void hold(Player player) {
        Objects.requireNonNull(player, "player");
        keeper.arrive(player);
        AuthState state = sessions.state(player.getUniqueId()).orElse(null);
        if (state instanceof AuthState.Authenticated in) {
            if (duty.owes(player)) {
                duty.hold(player, in, () -> {
                    keeper.giveBack(player);
                    arrivedIn(player, in);
                });
            } else {
                arrivedIn(player, in);
            }
            return;
        }
        if (state == null) {
            return;
        }
        reports.waiting(player);
        notices.deliver(player, false);
        clock.start(player);
        screens.offer(player, state);
        greeter.greet(player, greeting(state));
    }

    private void arrivedIn(Player player, AuthState.Authenticated in) {
        if (!in.method().fromTheNetwork()) {
            reports.loggedIn(player, in.method());
        }
        remembering.loggedIn(player, in);
        records.loggedIn(player, in);
        welcomes.take(player.getUniqueId())
                .or(() -> in.method() == AuthMethod.BEDROCK
                                || in.method() == AuthMethod.PREMIUM
                                || in.method() == AuthMethod.SESSION
                        ? Optional.of(AuthSettings.Moment.LOGGED_IN)
                        : Optional.empty())
                .ifPresent(moment -> greeter.welcome(player, moment));
        notices.deliver(player, true);
    }

    public void leave(Player player) {
        greeter.forget(player);
        notices.forget(player.getUniqueId());
        sessions.state(player.getUniqueId())
                .filter(AuthState.Authenticated.class::isInstance)
                .map(AuthState.Authenticated.class::cast)
                .ifPresent(records::left);
    }

    public void languageKnown(Player player) {
        greeter.languageKnown(player);
    }

    public void open(Player player, AuthSettings.Moment moment) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(moment, "moment");
        if (sessions.state(player.getUniqueId()).orElse(null) instanceof AuthState.Authenticated in
                && duty.owes(player)) {
            duty.hold(player, in, () -> letIn(player, moment));
            return;
        }
        letIn(player, moment);
    }

    private void letIn(Player player, AuthSettings.Moment moment) {
        greeter.forget(player);
        screens.withdraw(player);
        keeper.giveBack(player);
        sessions.state(player.getUniqueId())
                .filter(AuthState.Authenticated.class::isInstance)
                .map(AuthState.Authenticated.class::cast)
                .ifPresent(in -> {
                    reports.loggedIn(player, in.method());
                    remembering.loggedIn(player, in);
                    records.loggedIn(player, in);
                });
        moments.fire(player, moment);
        notices.deliver(player, true);
    }

    private static AuthSettings.Moment greeting(@Nullable AuthState state) {
        if (state instanceof AuthState.Unregistered) {
            return AuthSettings.Moment.JOIN_UNREGISTERED;
        }
        return state instanceof AuthState.SecondFactor
                ? AuthSettings.Moment.JOIN_CODE
                : AuthSettings.Moment.JOIN_REGISTERED;
    }
}
