package com.uxplima.auth.paper.adapter.inbound.listener;

import java.time.Clock;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;

import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.destroystokyo.paper.profile.ProfileProperty;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.network.ClaimRefusal;
import com.uxplima.auth.domain.network.Claims;
import com.uxplima.auth.domain.state.AuthMethod;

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
            Optional::empty,
            () -> "",
            id -> Optional.empty(),
            (id, dialogs) -> {},
            Clock.systemUTC(),
            Logger.getLogger(NetworkDoor.class.getName()));

    private final Supplier<Optional<Claims>> claims;
    private final Supplier<String> here;
    private final Function<UUID, Optional<Account>> accounts;
    private final BiConsumer<UUID, Boolean> clients;
    private final Clock clock;
    private final Logger logger;

    public NetworkDoor(
            Supplier<Optional<Claims>> claims,
            Supplier<String> here,
            Function<UUID, Optional<Account>> accounts,
            BiConsumer<UUID, Boolean> clients,
            Clock clock,
            Logger logger) {
        this.claims = Objects.requireNonNull(claims, "claims");
        this.here = Objects.requireNonNull(here, "here");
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
        if (sealed.isEmpty()) {
            return new Reading.None();
        }
        profile.removeProperty(PROPERTY);
        event.setPlayerProfile(profile);
        Optional<Claims> reader = claims.get();
        if (reader.isEmpty()) {
            return new Reading.None();
        }
        return switch (reader.get()
                .read(
                        sealed.get(),
                        Claim.Direction.TO_SERVER,
                        event.getUniqueId(),
                        event.getName(),
                        here.get(),
                        clock.instant())) {
            case Claims.Reading.Refused refused -> refused(event.getName(), refused.why());
            case Claims.Reading.Valid valid -> standing(event.getName(), valid.claim());
        };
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
