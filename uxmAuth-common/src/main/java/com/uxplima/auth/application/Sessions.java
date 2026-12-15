package com.uxplima.auth.application;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.UnaryOperator;

import com.uxplima.auth.domain.state.AuthState;

public final class Sessions {

    public record Held(long generation, AuthState state, String visit, String host, boolean chose) {
        public Held {
            Objects.requireNonNull(state, "state");
            Objects.requireNonNull(visit, "visit");
            Objects.requireNonNull(host, "host");
        }

        private Held changed(AuthState next) {
            return new Held(generation, next, visit, host, chose);
        }
    }

    private final Map<UUID, Held> states = new ConcurrentHashMap<>();
    private final AtomicLong generations = new AtomicLong();

    public long open(UUID connection, AuthState state) {
        return open(connection, state, UUID.randomUUID().toString());
    }

    public long open(UUID connection, AuthState state, String visit) {
        return open(connection, state, visit, "");
    }

    public long open(UUID connection, AuthState state, String visit, String host) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(visit, "visit");
        Objects.requireNonNull(host, "host");
        long generation = generations.incrementAndGet();
        states.put(connection, new Held(generation, state, visit, host, false));
        return generation;
    }

    public Optional<AuthState> state(UUID connection) {
        return held(connection).map(Held::state);
    }

    public Optional<Held> held(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        return Optional.ofNullable(states.get(connection));
    }

    public void close(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        states.remove(connection);
    }

    public boolean close(UUID connection, long generation) {
        Objects.requireNonNull(connection, "connection");
        AtomicBoolean closed = new AtomicBoolean();
        states.computeIfPresent(connection, (key, current) -> {
            if (current.generation() != generation) {
                return current;
            }
            closed.set(true);
            return null;
        });
        return closed.get();
    }

    public boolean isOpen(UUID connection) {
        Objects.requireNonNull(connection, "connection");
        return states.containsKey(connection);
    }

    public boolean holdsAccount(UUID account) {
        Objects.requireNonNull(account, "account");
        return states.values().stream().anyMatch(held -> switch (held.state()) {
            case AuthState.Unregistered unregistered -> false;
            case AuthState.Registered registered -> registered.account().id().equals(account);
            case AuthState.Replacing replacing -> replacing.account().id().equals(account);
            case AuthState.SecondFactor second -> second.account().id().equals(account);
            case AuthState.SettingUp settingUp -> settingUp.account().id().equals(account);
            case AuthState.Authenticated in -> in.account().id().equals(account);
        });
    }

    public boolean isOpen(UUID connection, long generation) {
        return held(connection).filter(held -> held.generation() == generation).isPresent();
    }

    public Optional<AuthState> update(UUID connection, UnaryOperator<AuthState> change) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(change, "change");
        Held after =
                states.computeIfPresent(connection, (key, current) -> current.changed(change.apply(current.state())));
        return Optional.ofNullable(after).map(Held::state);
    }

    public Optional<AuthState> update(UUID connection, long generation, UnaryOperator<AuthState> change) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(change, "change");
        AtomicBoolean same = new AtomicBoolean();
        Held after = states.computeIfPresent(connection, (key, current) -> {
            if (current.generation() != generation) {
                return current;
            }
            same.set(true);
            return current.changed(change.apply(current.state()));
        });
        return same.get() && after != null ? Optional.of(after.state()) : Optional.empty();
    }

    public void chose(UUID connection, boolean remember) {
        Objects.requireNonNull(connection, "connection");
        states.computeIfPresent(
                connection,
                (key, current) ->
                        new Held(current.generation(), current.state(), current.visit(), current.host(), remember));
    }
}
