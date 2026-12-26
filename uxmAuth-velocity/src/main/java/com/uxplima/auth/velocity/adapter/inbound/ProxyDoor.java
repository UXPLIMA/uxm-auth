package com.uxplima.auth.velocity.adapter.inbound;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.uxplima.auth.application.ReadTheName;
import com.uxplima.auth.application.premium.AtTheDoor;
import com.uxplima.auth.application.premium.LetPremiumIn;
import com.uxplima.auth.application.premium.Moves;
import com.uxplima.auth.application.premium.PremiumAdmission;
import com.uxplima.auth.domain.name.NameVerdict;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.Decision;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.premium.Refusal;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.auth.domain.state.AuthState;
import com.velocitypowered.api.util.GameProfile;
import org.jspecify.annotations.Nullable;

public final class ProxyDoor {

    public sealed interface Gate {

        record Online() implements Gate {}

        record Offline() implements Gate {}

        record Refused(Refusal why, Optional<PlayerName> movedTo) implements Gate {
            public Refused {
                Objects.requireNonNull(why, "why");
                Objects.requireNonNull(movedTo, "movedTo");
            }
        }

        record BadName(NameVerdict verdict) implements Gate {
            public BadName {
                Objects.requireNonNull(verdict, "verdict");
            }
        }
    }

    public sealed interface Arrival {

        record Asked() implements Arrival {}

        record Untouched() implements Arrival {}

        record Usual(boolean unverified, boolean explain, boolean marked) implements Arrival {}

        record Premium(AuthState.Authenticated state) implements Arrival {
            public Premium {
                Objects.requireNonNull(state, "state");
            }
        }

        record Refused(Refusal why) implements Arrival {
            public Refused {
                Objects.requireNonNull(why, "why");
            }
        }
    }

    private record Kept(
            Arrival arrival,
            @Nullable AuthState state,
            Instant at,
            @Nullable UUID id) {

        Kept(Arrival arrival, @Nullable AuthState state, Instant at) {
            this(arrival, state, at, null);
        }

        Kept under(UUID decided) {
            return new Kept(arrival, state, at, decided);
        }
    }

    private static final Duration KEEP = Duration.ofMinutes(1);

    private final AtTheDoor door;
    private final Supplier<Duration> keep;
    private final LetPremiumIn premium;
    private final Moves moves;
    private final ReadTheName names;
    private final Supplier<DomainMark> mark;
    private final UuidScheme scheme;
    private final Clock clock;
    private final Map<InetSocketAddress, Kept> kept = new ConcurrentHashMap<>();
    private final Map<String, Instant> asked = new ConcurrentHashMap<>();

    public ProxyDoor(
            AtTheDoor door,
            LetPremiumIn premium,
            Moves moves,
            ReadTheName names,
            Supplier<DomainMark> mark,
            UuidScheme scheme,
            Clock clock) {
        this(door, premium, moves, names, mark, scheme, clock, () -> KEEP);
    }

    public ProxyDoor(
            AtTheDoor door,
            LetPremiumIn premium,
            Moves moves,
            ReadTheName names,
            Supplier<DomainMark> mark,
            UuidScheme scheme,
            Clock clock,
            Supplier<Duration> keep) {
        this.keep = Objects.requireNonNull(keep, "keep");
        this.door = Objects.requireNonNull(door, "door");
        this.premium = Objects.requireNonNull(premium, "premium");
        this.moves = Objects.requireNonNull(moves, "moves");
        this.names = Objects.requireNonNull(names, "names");
        this.mark = Objects.requireNonNull(mark, "mark");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Gate preLogin(String name, InetSocketAddress remote, String host) {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(remote, "remote");
        Objects.requireNonNull(host, "host");
        letGo();
        String ip = remote.getAddress().getHostAddress();
        if (asked.remove(key(ip, name)) != null) {
            door.failed(ip, new PlayerName(name));
        }
        return switch (door.decide(name, ip, host)) {
            case Decision.Handshake handshake -> {
                asked.put(key(ip, name), clock.instant());
                kept.put(remote, new Kept(new Arrival.Asked(), null, clock.instant()));
                yield new Gate.Online();
            }
            case Decision.Cracked cracked -> offline(name, remote, cracked);
            case Decision.Refuse refuse ->
                new Gate.Refused(
                        refuse.why(),
                        refuse.why() == Refusal.PAID_NAME ? moves.movedTo(new PlayerName(name)) : Optional.empty());
        };
    }

    public GameProfile profile(GameProfile original, boolean online, InetSocketAddress remote) {
        Objects.requireNonNull(original, "original");
        Objects.requireNonNull(remote, "remote");
        if (online) {
            return proved(original, remote);
        }
        Kept mine = kept.get(remote);
        AuthState state = mine == null ? null : mine.state();
        if (mine == null || state == null) {
            return original;
        }
        PlayerName name = nameOf(state);
        UUID id = mine.id();
        if (id == null) {
            id = idOf(state, original.getId(), original.getName());
            kept.replace(remote, mine, mine.under(id));
        }
        if (id.equals(original.getId()) && name.value().equals(original.getName())) {
            return original;
        }
        return new GameProfile(id, name.value(), original.getProperties());
    }

    public Optional<Arrival> arrival(InetSocketAddress remote) {
        return Optional.ofNullable(kept.get(Objects.requireNonNull(remote, "remote")))
                .map(Kept::arrival);
    }

    public void untouched(InetSocketAddress remote) {
        kept.put(Objects.requireNonNull(remote, "remote"), new Kept(new Arrival.Untouched(), null, clock.instant()));
    }

    public void failed(InetSocketAddress remote) {
        kept.put(
                Objects.requireNonNull(remote, "remote"),
                new Kept(new Arrival.Refused(Refusal.LOOKUP_FAILED), null, clock.instant()));
    }

    public void gone(InetSocketAddress remote) {
        kept.remove(Objects.requireNonNull(remote, "remote"));
    }

    private Gate offline(String raw, InetSocketAddress remote, Decision.Cracked cracked) {
        ReadTheName.Reading reading = cracked.marked() ? names.readMarked(raw, mark.get()) : names.read(raw);
        if (reading instanceof ReadTheName.Reading.Refused refused) {
            return new Gate.BadName(refused.verdict());
        }
        AuthState state = ((ReadTheName.Reading.Opens) reading).state();
        kept.put(
                remote,
                new Kept(
                        new Arrival.Usual(cracked.unverified(), cracked.explain(), cracked.marked()),
                        state,
                        clock.instant()));
        return new Gate.Offline();
    }

    private GameProfile proved(GameProfile original, InetSocketAddress remote) {
        String ip = remote.getAddress().getHostAddress();
        PlayerName name = new PlayerName(original.getName());
        asked.remove(key(ip, original.getName()));
        door.passed(ip, name);
        switch (premium.admit(original.getId(), name, ip, door.ownerAsked(ip, name))) {
            case PremiumAdmission.In in -> {
                kept.put(remote, new Kept(new Arrival.Premium(in.state()), in.state(), clock.instant()));
                return new GameProfile(in.state().account().id(), original.getName(), original.getProperties());
            }
            case PremiumAdmission.Refused refused -> {
                kept.put(remote, new Kept(new Arrival.Refused(refused.why()), null, clock.instant()));
                return original;
            }
        }
    }

    private static PlayerName nameOf(AuthState state) {
        return state instanceof AuthState.Registered registered
                ? registered.account().name()
                : ((AuthState.Unregistered) state).name();
    }

    private UUID idOf(AuthState state, UUID given, String typed) {
        if (state instanceof AuthState.Registered registered) {
            return registered.account().id();
        }
        PlayerName name = ((AuthState.Unregistered) state).name();
        boolean derived = scheme != UuidScheme.RANDOM && name.value().equals(typed);
        return names.newcomerId(derived ? given : scheme.idFor(name, Optional.empty(), Optional.empty()));
    }

    private void letGo() {
        Instant now = clock.instant();
        Instant decided = now.minus(keep.get());
        kept.values().removeIf(entry -> entry.at().isBefore(decided));
        Instant before = now.minus(KEEP);
        asked.values().removeIf(at -> at.isBefore(before));
    }

    private static String key(String ip, String name) {
        return ip + "|" + name.toLowerCase(Locale.ROOT);
    }
}
