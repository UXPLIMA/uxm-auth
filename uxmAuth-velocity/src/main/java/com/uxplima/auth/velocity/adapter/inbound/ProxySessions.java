package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BiConsumer;

import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.state.AuthMethod;
import org.jspecify.annotations.Nullable;

public final class ProxySessions {

    private record Session(Claim.Standing standing, boolean greeted, Claim.Waiting door, boolean ours) {}

    private static final Claim.Waiting NOTHING = new Claim.Waiting(false, false, false);

    private record Visit(@Nullable String current, @Nullable String pending) {}

    private final Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    private final Map<UUID, Visit> visits = new ConcurrentHashMap<>();
    private final BiConsumer<UUID, AuthMethod> onLogin;

    public ProxySessions() {
        this((id, method) -> {});
    }

    public ProxySessions(BiConsumer<UUID, AuthMethod> onLogin) {
        this.onLogin = Objects.requireNonNull(onLogin, "onLogin");
    }

    public void waiting(UUID id, Claim.Waiting flags) {
        Objects.requireNonNull(flags, "flags");
        sessions.put(Objects.requireNonNull(id, "id"), new Session(flags, false, flags, true));
    }

    public void untouched(UUID id) {
        sessions.put(Objects.requireNonNull(id, "id"), new Session(NOTHING, false, NOTHING, false));
    }

    public void code(UUID id, AuthMethod method) {
        Objects.requireNonNull(method, "method");
        sessions.compute(
                Objects.requireNonNull(id, "id"),
                (key, session) -> session == null
                        ? new Session(new Claim.Code(method), false, NOTHING, true)
                        : new Session(new Claim.Code(method), false, session.door(), session.ours()));
    }

    public Optional<AuthMethod> passed(UUID id) {
        Session session = sessions.get(Objects.requireNonNull(id, "id"));
        return session != null && session.standing() instanceof Claim.Code code
                ? Optional.of(code.method())
                : Optional.empty();
    }

    public void loggedIn(UUID id, AuthMethod method) {
        login(id, method, false);
    }

    public void reported(UUID id, AuthMethod method) {
        login(id, method, true);
    }

    public void loggedOut(UUID id) {
        Objects.requireNonNull(id, "id");
        sessions.computeIfPresent(
                id, (key, session) -> new Session(session.door(), false, session.door(), session.ours()));
    }

    private void login(UUID id, AuthMethod method, boolean greeted) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(method, "method");
        AtomicBoolean fresh = new AtomicBoolean();
        sessions.compute(id, (key, session) -> {
            fresh.set(session == null || !(session.standing() instanceof Claim.LoggedIn));
            return session == null
                    ? new Session(new Claim.LoggedIn(method), greeted, NOTHING, true)
                    : new Session(new Claim.LoggedIn(method), greeted, session.door(), session.ours());
        });
        if (fresh.get()) {
            onLogin.accept(id, method);
        }
    }

    public Optional<AuthMethod> way(UUID id) {
        Session session = sessions.get(Objects.requireNonNull(id, "id"));
        return session != null && session.standing() instanceof Claim.LoggedIn in
                ? Optional.of(in.method())
                : Optional.empty();
    }

    public Optional<Claim.Standing> nextStanding(UUID id) {
        Objects.requireNonNull(id, "id");
        Session[] told = new Session[1];
        sessions.computeIfPresent(id, (key, session) -> {
            told[0] = session;
            return session.standing() instanceof Claim.LoggedIn
                    ? new Session(session.standing(), true, session.door(), session.ours())
                    : session;
        });
        Session session = told[0];
        if (session == null) {
            return Optional.empty();
        }
        if (!session.greeted()) {
            return Optional.of(session.standing());
        }
        boolean remembered =
                session.standing() instanceof Claim.LoggedIn in && in.method().remembered();
        return Optional.of(new Claim.LoggedIn(remembered ? AuthMethod.NETWORK_SESSION : AuthMethod.NETWORK));
    }

    public Optional<Claim.Waiting> door(UUID id) {
        return Optional.ofNullable(sessions.get(Objects.requireNonNull(id, "id")))
                .map(Session::door);
    }

    public boolean waitsAtTheProxy(UUID id) {
        Session session = sessions.get(Objects.requireNonNull(id, "id"));
        return session != null
                && session.ours()
                && (session.standing() instanceof Claim.Waiting || session.standing() instanceof Claim.Code);
    }

    public boolean loggedIn(UUID id) {
        Session session = sessions.get(Objects.requireNonNull(id, "id"));
        return session != null && session.standing() instanceof Claim.LoggedIn;
    }

    public void wrote(UUID id, String nonce) {
        Objects.requireNonNull(nonce, "nonce");
        visits.compute(
                Objects.requireNonNull(id, "id"),
                (key, visit) -> new Visit(visit == null ? null : visit.current(), nonce));
    }

    public void arrived(UUID id) {
        visits.computeIfPresent(
                Objects.requireNonNull(id, "id"),
                (key, visit) -> visit.pending() == null ? visit : new Visit(visit.pending(), null));
    }

    public Optional<String> visit(UUID id) {
        return Optional.ofNullable(visits.get(Objects.requireNonNull(id, "id"))).map(Visit::current);
    }

    public void forget(UUID id) {
        sessions.remove(Objects.requireNonNull(id, "id"));
        visits.remove(id);
    }
}
