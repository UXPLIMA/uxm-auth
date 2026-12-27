package com.uxplima.auth.paper.adapter.inbound.listener;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.logging.Logger;

import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.network.ClaimRefusal;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.paper.adapter.outbound.network.NetworkMember;

public final class NetworkDoor {

    public static final String PROPERTY = Claims.PROPERTY;

    public sealed interface Reading {

        record None() implements Reading {}

        record LoggedIn(Account account, AuthMethod method, String visit) implements Reading {
            public LoggedIn {
                Objects.requireNonNull(account, "account");
                Objects.requireNonNull(method, "method");
                Objects.requireNonNull(visit, "visit");
            }
        }

        record Code(Account account, AuthMethod method, String visit) implements Reading {
            public Code {
                Objects.requireNonNull(account, "account");
                Objects.requireNonNull(method, "method");
                Objects.requireNonNull(visit, "visit");
            }
        }

        record Waiting(Claim.Waiting flags, String visit) implements Reading {
            public Waiting {
                Objects.requireNonNull(flags, "flags");
                Objects.requireNonNull(visit, "visit");
            }
        }

        record Refused() implements Reading {}
    }

    private static final NetworkDoor NONE = new NetworkDoor(
            Optional.empty(),
            id -> Optional.empty(),
            (id, dialogs) -> {},
            Clock.systemUTC(),
            Logger.getLogger(NetworkDoor.class.getName()));

    private final Optional<NetworkMember> member;
    private final Function<UUID, Optional<Account>> accounts;
    private final BiConsumer<UUID, Boolean> clients;
    private final Clock clock;
    private final Logger logger;

    public NetworkDoor(
            NetworkMember member,
            Function<UUID, Optional<Account>> accounts,
            BiConsumer<UUID, Boolean> clients,
            Clock clock,
            Logger logger) {
        this(Optional.of(member), accounts, clients, clock, logger);
    }

    private NetworkDoor(
            Optional<NetworkMember> member,
            Function<UUID, Optional<Account>> accounts,
            BiConsumer<UUID, Boolean> clients,
            Clock clock,
            Logger logger) {
        this.member = Objects.requireNonNull(member, "member");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.clients = Objects.requireNonNull(clients, "clients");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public static NetworkDoor none() {
        return NONE;
    }

    public Reading read(AsyncPlayerPreLoginEvent event) {
        Objects.requireNonNull(event, "event");
        PlayerProfile profile = event.getPlayerProfile();
        Optional<String> sealed = profile.getProperties().stream()
                .filter(property -> property.getName().equals(PROPERTY))
                .map(ProfileProperty::getValue)
                .findFirst();
        if (sealed.isEmpty() || member.isEmpty()) {
            return new Reading.None();
        }
        NetworkMember here = member.get();
        profile.removeProperty(PROPERTY);
        event.setPlayerProfile(profile);
        Optional<Claims> reader = here.claims();
        if (reader.isEmpty()) {
            here.passedOver();
            return new Reading.None();
        }
        return switch (read(reader.get(), sealed.get(), event, here.writtenName())) {
            case Claims.Reading.Refused refused -> {
                here.refused();
                Reading turnedAway = refused(event.getName(), refused.why());
                yield refused.why() == ClaimRefusal.BAD_SIGNATURE && here.guessedTheSecret()
                        ? new Reading.None()
                        : turnedAway;
            }
            case Claims.Reading.Valid valid -> {
                here.took(valid.claim().server());
                yield standing(event.getName(), valid.claim());
            }
        };
    }

    private Claims.Reading read(Claims reader, String sealed, AsyncPlayerPreLoginEvent event, String written) {
        UUID id = event.getUniqueId();
        String name = event.getName();
        Instant now = clock.instant();
        return written.isBlank()
                ? reader.readForAnyServer(sealed, Claim.Direction.TO_SERVER, id, name, now)
                : reader.read(sealed, Claim.Direction.TO_SERVER, id, name, written, now);
    }

    private Reading standing(String name, Claim claim) {
        clients.accept(claim.id(), claim.dialogs());
        return switch (claim.standing()) {
            case Claim.Waiting waiting -> new Reading.Waiting(waiting, claim.nonce());
            case Claim.LoggedIn in ->
                accounts.apply(claim.id())
                        .<Reading>map(account -> new Reading.LoggedIn(account, in.method(), claim.nonce()))
                        .orElseGet(() -> noAccount(name));
            case Claim.Code code ->
                accounts.apply(claim.id())
                        .<Reading>map(account -> new Reading.Code(account, code.method(), claim.nonce()))
                        .orElseGet(() -> noAccount(name));
        };
    }

    private Reading refused(String name, ClaimRefusal why) {
        logger.warning(
                "The proxy's claim for " + printable(name) + " was refused (" + why.name() + "). " + why.advice());
        return new Reading.Refused();
    }

    private Reading noAccount(String name) {
        logger.warning("The proxy's claim for " + printable(name) + " was refused (NO_ACCOUNT). Check that the proxy"
                + " and this server read the same database.");
        return new Reading.Refused();
    }

    private static String printable(String name) {
        return name.replaceAll("\\p{Cntrl}", "?");
    }
}
