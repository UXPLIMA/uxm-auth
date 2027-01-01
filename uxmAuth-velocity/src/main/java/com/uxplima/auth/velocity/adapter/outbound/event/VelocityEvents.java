package com.uxplima.auth.velocity.adapter.outbound.event;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import com.uxplima.auth.api.velocity.event.BanEvent;
import com.uxplima.auth.api.velocity.event.FailedLoginEvent;
import com.uxplima.auth.api.velocity.event.LoginEvent;
import com.uxplima.auth.api.velocity.event.PreLoginEvent;
import com.uxplima.auth.api.velocity.event.PreRegisterEvent;
import com.uxplima.auth.api.velocity.event.RegisterEvent;
import com.uxplima.auth.api.velocity.event.VouchEvent;
import com.uxplima.auth.application.SessionsAuthApi;
import com.uxplima.auth.application.port.AuthEvents;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.state.AuthMethod;
import com.velocitypowered.api.proxy.Player;

public final class VelocityEvents implements AuthEvents {

    public interface Bus {
        CompletableFuture<?> ask(Object event);

        void tell(Object event);
    }

    private final Function<UUID, Optional<Player>> online;
    private final Bus bus;

    public VelocityEvents(Function<UUID, Optional<Player>> online, Bus bus) {
        this.online = Objects.requireNonNull(online, "online");
        this.bus = Objects.requireNonNull(bus, "bus");
    }

    @Override
    public Optional<String> beforeLogin(UUID connection) {
        return online.apply(Objects.requireNonNull(connection, "connection")).flatMap(player -> {
            PreLoginEvent event = new PreLoginEvent(player);
            bus.ask(event).join();
            return event.refusal();
        });
    }

    @Override
    public Optional<String> beforeRegister(UUID connection) {
        return online.apply(Objects.requireNonNull(connection, "connection")).flatMap(player -> {
            PreRegisterEvent event = new PreRegisterEvent(player);
            bus.ask(event).join();
            return event.refusal();
        });
    }

    public boolean vouched(Player player, UUID account, String name) {
        VouchEvent event = new VouchEvent(player, account, name);
        bus.ask(event).join();
        return event.vouched();
    }

    @Override
    public void wrongPassword(UUID connection, int attemptsLeft) {
        online.apply(Objects.requireNonNull(connection, "connection"))
                .ifPresent(player -> bus.tell(new FailedLoginEvent(player, attemptsLeft)));
    }

    @Override
    public void passwordChanged(UUID account, PlayerName name) {}

    @Override
    public void unregistered(UUID account, PlayerName name) {}

    @Override
    public void kindSwitched(UUID account, PlayerName name, AccountKind to) {}

    public void banned(String address, Duration length) {
        bus.tell(new BanEvent(address, length));
    }

    public void loggedIn(UUID id, AuthMethod method) {
        Objects.requireNonNull(method, "method");
        online.apply(Objects.requireNonNull(id, "id")).ifPresent(player -> {
            if (method == AuthMethod.REGISTERED) {
                bus.tell(new RegisterEvent(player));
            }
            bus.tell(new LoginEvent(player, SessionsAuthApi.way(method)));
        });
    }
}
