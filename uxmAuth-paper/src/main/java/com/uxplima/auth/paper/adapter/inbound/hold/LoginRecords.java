package com.uxplima.auth.paper.adapter.inbound.hold;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import org.bukkit.entity.Player;

import com.uxplima.auth.application.factor.FactorStates;
import com.uxplima.auth.application.port.LoginHistory;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import org.jspecify.annotations.Nullable;

public final class LoginRecords {

    @FunctionalInterface
    public interface Landed {
        void landed(UUID account, PlayerName name, String address, AuthMethod method);
    }

    private final LoginHistory history;
    private final Consumer<Runnable> async;
    private final Clock clock;
    private final Consumer<String> warn;
    private final Landed landed;
    private final @Nullable FactorStates factors;
    private final BiConsumer<Player, AuthMethod> here;

    public LoginRecords(LoginHistory history, Consumer<Runnable> async, Clock clock, Consumer<String> warn) {
        this(history, async, clock, warn, (account, name, address, method) -> {});
    }

    public LoginRecords(
            LoginHistory history, Consumer<Runnable> async, Clock clock, Consumer<String> warn, Landed landed) {
        this(history, async, clock, warn, landed, null);
    }

    public LoginRecords(
            LoginHistory history,
            Consumer<Runnable> async,
            Clock clock,
            Consumer<String> warn,
            Landed landed,
            @Nullable FactorStates factors) {
        this(history, async, clock, warn, landed, factors, (player, method) -> {});
    }

    public LoginRecords(
            LoginHistory history,
            Consumer<Runnable> async,
            Clock clock,
            Consumer<String> warn,
            Landed landed,
            @Nullable FactorStates factors,
            BiConsumer<Player, AuthMethod> here) {
        this.here = Objects.requireNonNull(here, "here");
        this.factors = factors;
        this.history = Objects.requireNonNull(history, "history");
        this.async = Objects.requireNonNull(async, "async");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.warn = Objects.requireNonNull(warn, "warn");
        this.landed = Objects.requireNonNull(landed, "landed");
    }

    public void loggedIn(Player player, AuthState.Authenticated in) {
        Objects.requireNonNull(player, "player");
        here.accept(player, Objects.requireNonNull(in, "in").method());
        FactorStates known = factors;
        if (known != null) {
            UUID id = Objects.requireNonNull(in, "in").account().id();
            async.accept(() -> readFactors(known, id));
        }
        if (Objects.requireNonNull(in, "in").method().fromTheNetwork()) {
            return;
        }
        InetSocketAddress from = player.getAddress();
        String address = from == null || from.getAddress() == null
                ? ""
                : from.getAddress().getHostAddress();
        UUID account = in.account().id();
        PlayerName name = in.account().name();
        AuthMethod way = in.method();
        LoginHistory.Entry entry = new LoginHistory.Entry(clock.instant(), address, in.method());
        async.accept(() -> {
            try {
                landed.landed(account, name, address, way);
            } catch (RuntimeException failed) {
                warn.accept("A login could not be told to the alerts: " + failed.getMessage());
            }
            try {
                history.record(account, entry);
            } catch (RuntimeException failed) {
                warn.accept("A login could not be written to the history: " + failed.getMessage());
            }
        });
    }

    private void readFactors(FactorStates known, UUID account) {
        try {
            known.refresh(account);
        } catch (RuntimeException failed) {
            warn.accept("A second factor could not be read for a placeholder: " + failed.getMessage());
        }
    }

    public void left(AuthState.Authenticated in) {
        FactorStates known = factors;
        if (known != null) {
            known.forget(Objects.requireNonNull(in, "in").account().id());
        }
    }

    public void prune(Duration keep) {
        history.prune(clock.instant().minus(Objects.requireNonNull(keep, "keep")));
    }
}
