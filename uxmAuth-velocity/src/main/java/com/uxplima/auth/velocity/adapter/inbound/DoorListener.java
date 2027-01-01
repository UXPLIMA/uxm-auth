package com.uxplima.auth.velocity.adapter.inbound;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Predicate;

import com.uxplima.auth.adapter.outbound.DoorWords;
import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.protection.Admission;
import com.uxplima.auth.application.protection.Remember;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.premium.Refusal;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.ResultedEvent;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.event.player.GameProfileRequestEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.util.GameProfile;
import org.slf4j.Logger;

public final class DoorListener {

    private static final short LATE = -1000;

    private final Function<UUID, Optional<Account>> accounts;
    private final Remember remember;
    private final Admission admission;
    private final ProxyDoor door;
    private final ProxySessions sessions;
    private final DoorWords words;
    private final Logger logger;
    private final SecondStep secondStep;
    private final Function<UUID, Optional<Player>> online;
    private final Waiters waiters;
    private final Vouching vouching;

    private final Set<InetSocketAddress> settledEarly = ConcurrentHashMap.newKeySet();

    private final Set<InetSocketAddress> turnedAway = ConcurrentHashMap.newKeySet();

    public DoorListener(
            ProxyDoor door,
            Admission admission,
            Remember remember,
            Function<UUID, Optional<Account>> accounts,
            ProxySessions sessions,
            DoorWords words,
            Logger logger) {
        this(door, admission, remember, accounts, sessions, words, logger, SecondStep.NONE);
    }

    public DoorListener(
            ProxyDoor door,
            Admission admission,
            Remember remember,
            Function<UUID, Optional<Account>> accounts,
            ProxySessions sessions,
            DoorWords words,
            Logger logger,
            SecondStep secondStep) {
        this(door, admission, remember, accounts, sessions, words, logger, secondStep, id -> Optional.empty());
    }

    public DoorListener(
            ProxyDoor door,
            Admission admission,
            Remember remember,
            Function<UUID, Optional<Account>> accounts,
            ProxySessions sessions,
            DoorWords words,
            Logger logger,
            SecondStep secondStep,
            Function<UUID, Optional<Player>> online) {
        this(
                door,
                admission,
                remember,
                accounts,
                sessions,
                words,
                logger,
                secondStep,
                online,
                new Waiters(Clock.systemUTC(), () -> Duration.ofMinutes(3)));
    }

    public DoorListener(
            ProxyDoor door,
            Admission admission,
            Remember remember,
            Function<UUID, Optional<Account>> accounts,
            ProxySessions sessions,
            DoorWords words,
            Logger logger,
            SecondStep secondStep,
            Function<UUID, Optional<Player>> online,
            Waiters waiters) {
        this(door, admission, remember, accounts, sessions, words, logger, secondStep, online, waiters, Vouching.NONE);
    }

    public DoorListener(
            ProxyDoor door,
            Admission admission,
            Remember remember,
            Function<UUID, Optional<Account>> accounts,
            ProxySessions sessions,
            DoorWords words,
            Logger logger,
            SecondStep secondStep,
            Function<UUID, Optional<Player>> online,
            Waiters waiters,
            Vouching vouching) {
        this.vouching = Objects.requireNonNull(vouching, "vouching");
        this.waiters = Objects.requireNonNull(waiters, "waiters");
        this.online = Objects.requireNonNull(online, "online");
        this.door = Objects.requireNonNull(door, "door");
        this.admission = Objects.requireNonNull(admission, "admission");
        this.remember = Objects.requireNonNull(remember, "remember");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.words = Objects.requireNonNull(words, "words");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.secondStep = Objects.requireNonNull(secondStep, "secondStep");
    }

    @Subscribe(priority = LATE)
    public EventTask onPreLogin(PreLoginEvent event) {
        return EventTask.async(() -> preLogin(event));
    }

    @Subscribe(priority = LATE)
    public EventTask onProfile(GameProfileRequestEvent event) {
        return EventTask.async(() -> profile(event));
    }

    @Subscribe
    public EventTask onLogin(LoginEvent event) {
        return EventTask.async(() -> login(event));
    }

    @Subscribe
    public void onLeft(DisconnectEvent event) {
        left(event);
    }

    void preLogin(PreLoginEvent event) {
        PreLoginEvent.PreLoginComponentResult before = event.getResult();
        if (!before.isAllowed()) {
            return;
        }
        String host = event.getConnection()
                .getVirtualHost()
                .map(InetSocketAddress::getHostString)
                .orElse("");
        if (ruledOut(event, host)) {
            return;
        }
        if (before.isForceOfflineMode()) {
            door.untouched(event.getConnection().getRemoteAddress());
            return;
        }
        decide(event, host);
    }

    private void decide(PreLoginEvent event, String host) {
        try {
            event.setResult(
                    switch (door.preLogin(
                            event.getUsername(), event.getConnection().getRemoteAddress(), host)) {
                        case ProxyDoor.Gate.Online online -> PreLoginEvent.PreLoginComponentResult.forceOnlineMode();
                        case ProxyDoor.Gate.Offline offline -> PreLoginEvent.PreLoginComponentResult.forceOfflineMode();
                        case ProxyDoor.Gate.Refused refused ->
                            PreLoginEvent.PreLoginComponentResult.denied(
                                    words.refusal(refused.why(), refused.movedTo()));
                        case ProxyDoor.Gate.BadName bad ->
                            PreLoginEvent.PreLoginComponentResult.denied(words.name(bad.verdict()));
                    });
        } catch (RuntimeException failure) {
            logger.warn(
                    "Could not decide how {} joins; the connection is turned away.",
                    printable(event.getUsername()),
                    failure);
            event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
                    words.refusal(Refusal.LOOKUP_FAILED, Optional.empty())));
        }
    }

    private boolean ruledOut(PreLoginEvent event, String host) {
        Ruling ruling = rule(
                admission,
                new Admission.Arrival(
                        event.getConnection().getRemoteAddress().getAddress().getHostAddress(), host));
        switch (ruling) {
            case Ruling.Passed passed -> {
                return false;
            }
            case Ruling.Ruled ruled -> {
                event.setResult(PreLoginEvent.PreLoginComponentResult.denied(words.admission(ruled.refused())));
                return true;
            }
            case Ruling.Failed failed -> {
                logger.warn(
                        "Could not check the address of {}; the connection is turned away.",
                        printable(event.getUsername()),
                        failed.failure());
                event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
                        words.refusal(Refusal.LOOKUP_FAILED, Optional.empty())));
                return true;
            }
        }
    }

    sealed interface Ruling {

        record Passed() implements Ruling {}

        record Ruled(Admission.Refused refused) implements Ruling {
            public Ruled {
                Objects.requireNonNull(refused, "refused");
            }
        }

        record Failed(RuntimeException failure) implements Ruling {
            public Failed {
                Objects.requireNonNull(failure, "failure");
            }
        }
    }

    static Ruling rule(Admission admission, Admission.Arrival arrival) {
        try {
            return admission.decide(arrival).<Ruling>map(Ruling.Ruled::new).orElseGet(Ruling.Passed::new);
        } catch (RuntimeException failure) {
            return new Ruling.Failed(failure);
        }
    }

    void profile(GameProfileRequestEvent event) {
        InetSocketAddress remote = event.getConnection().getRemoteAddress();
        try {
            event.setGameProfile(door.profile(event.getGameProfile(), event.isOnlineMode(), remote));
        } catch (RuntimeException failure) {
            logger.warn(
                    "Could not make the profile of {}; the connection is turned away.",
                    printable(event.getUsername()),
                    failure);
            door.failed(remote);
        }
    }

    void login(LoginEvent event) {
        Player player = event.getPlayer();
        if (turnedAway.contains(player.getRemoteAddress())) {
            event.setResult(ResultedEvent.ComponentResult.denied(words.alreadyOnline()));
            return;
        }
        Optional<Refusal> refusal =
                switch (door.arrival(player.getRemoteAddress()).orElse(null)) {
                    case ProxyDoor.Arrival.Usual usual -> {
                        if (!settledEarly.remove(player.getRemoteAddress())
                                && !waitOrResume(player.getUniqueId(), player.getUsername(), player, usual)) {
                            event.setResult(ResultedEvent.ComponentResult.denied(words.alreadyOnline()));
                        }
                        yield Optional.empty();
                    }
                    case ProxyDoor.Arrival.Premium premium -> {
                        if (!settledEarly.remove(player.getRemoteAddress())) {
                            passed(
                                    player.getUniqueId(),
                                    premium.state().account(),
                                    premium.state().method());
                        }
                        yield Optional.empty();
                    }
                    case ProxyDoor.Arrival.Untouched untouched -> {
                        sessions.untouched(player.getUniqueId());
                        yield Optional.empty();
                    }
                    case ProxyDoor.Arrival.Refused refused -> Optional.of(refused.why());
                    case ProxyDoor.Arrival.Asked asked -> Optional.of(Refusal.LOOKUP_FAILED);
                    case null -> Optional.of(Refusal.LOOKUP_FAILED);
                };
        refusal.ifPresent(
                why -> event.setResult(ResultedEvent.ComponentResult.denied(words.refusal(why, Optional.empty()))));
    }

    public sealed interface Early {

        record Waits(GameProfile profile) implements Early {
            public Waits {
                Objects.requireNonNull(profile, "profile");
            }
        }

        record Free() implements Early {}

        record Taken() implements Early {}
    }

    public Early settleEarly(Player player, Predicate<GameProfile> taken) {
        Objects.requireNonNull(taken, "taken");
        InetSocketAddress remote = Objects.requireNonNull(player, "player").getRemoteAddress();
        ProxyDoor.Arrival arrival = door.arrival(remote).orElse(null);
        if (arrival instanceof ProxyDoor.Arrival.Premium premium) {
            return owesTheCode(player, remote, premium.state(), taken);
        }
        if (!(arrival instanceof ProxyDoor.Arrival.Usual usual)) {
            return new Early.Free();
        }
        GameProfile profile = door.profile(player.getGameProfile(), false, remote);
        if (!hold(remote, profile, taken)) {
            return new Early.Taken();
        }
        if (!waitOrResume(profile.getId(), profile.getName(), player, usual)) {
            if (player.isActive()) {
                turnedAway.add(remote);
            }
            return new Early.Taken();
        }
        settledEarly.add(remote);
        return sessions.waitsAtTheProxy(profile.getId()) ? new Early.Waits(profile) : new Early.Free();
    }

    private Early owesTheCode(
            Player player, InetSocketAddress remote, AuthState.Authenticated proved, Predicate<GameProfile> taken) {
        Account account = proved.account();
        if (!secondStep.asks(account, proved.method())) {
            return new Early.Free();
        }
        GameProfile profile = new GameProfile(account.id(), account.name().value(), player.getGameProfileProperties());
        if (!hold(remote, profile, taken)) {
            return new Early.Taken();
        }
        passed(account.id(), account, proved.method());
        settledEarly.add(remote);
        return sessions.waitsAtTheProxy(account.id()) ? new Early.Waits(profile) : new Early.Free();
    }

    private boolean hold(InetSocketAddress remote, GameProfile profile, Predicate<GameProfile> taken) {
        if (taken.test(profile) || !waiters.hold(remote, profile.getId(), profile.getName())) {
            turnedAway.add(remote);
            return false;
        }
        return true;
    }

    private boolean waitOrResume(UUID id, String name, Player player, ProxyDoor.Arrival.Usual usual) {
        Claim.Waiting waiting = new Claim.Waiting(usual.unverified(), usual.explain(), usual.marked());
        sessions.waiting(id, waiting);
        Account account = accounts.apply(id)
                .filter(found -> found.name().value().equals(name))
                .filter(found -> found.password() != null)
                .orElse(null);
        if (account == null) {
            return true;
        }
        String address = player.getRemoteAddress().getAddress().getHostAddress();
        String host =
                player.getVirtualHost().map(InetSocketAddress::getHostString).orElse("");
        boolean vouched = vouched(player, account);
        boolean resumes = !vouched && remember.resumes(id, address, host);
        boolean owesTheCode =
                (vouched || resumes) && secondStep.asks(account, vouched ? AuthMethod.PASSWORD : AuthMethod.SESSION);
        if (vouched && !owesTheCode) {
            record(account, address);
        }
        if (!player.isActive() || heldByAnother(player, id)) {
            return false;
        }
        sessions.waiting(id, waiting);
        if (vouched || resumes) {
            stands(id, vouched ? AuthMethod.FORCED : AuthMethod.SESSION, owesTheCode);
        }
        return true;
    }

    private boolean vouched(Player player, Account account) {
        try {
            return vouching.vouches(player, account);
        } catch (RuntimeException failure) {
            logger.warn(
                    "Could not ask whether {} is vouched for; the player logs in as usual.",
                    printable(account.name().value()),
                    failure);
            return false;
        }
    }

    private void record(Account account, String address) {
        try {
            vouching.letIn(account, address);
        } catch (RuntimeException failure) {
            logger.warn(
                    "Could not record the login of {}.",
                    printable(account.name().value()),
                    failure);
        }
    }

    private void passed(UUID id, Account account, AuthMethod method) {
        stands(id, method, secondStep.asks(account, method));
    }

    private void stands(UUID id, AuthMethod method, boolean owesTheCode) {
        if (owesTheCode) {
            sessions.code(id, method);
        } else {
            sessions.loggedIn(id, method);
        }
    }

    void left(DisconnectEvent event) {
        Player player = event.getPlayer();
        InetSocketAddress remote = player.getRemoteAddress();
        settledEarly.remove(remote);
        boolean refused = turnedAway.remove(remote);
        door.gone(remote);
        Optional<UUID> waited = waiters.release(remote);
        if (refused) {
            return;
        }
        forget(player, player.getUniqueId());
        waited.filter(id -> !id.equals(player.getUniqueId())).ifPresent(id -> forget(player, id));
    }

    private void forget(Player player, UUID id) {
        if (heldByAnother(player, id) || waiters.heldByAnother(player.getRemoteAddress(), id)) {
            return;
        }
        sessions.forget(id);
    }

    private boolean heldByAnother(Player player, UUID id) {
        return online.apply(id).filter(held -> held != player).isPresent();
    }

    public void leftTheWorld(Player player) {
        waiters.release(Objects.requireNonNull(player, "player").getRemoteAddress());
    }

    static String printable(String name) {
        return name.replaceAll("\\p{Cntrl}", "?");
    }

    ProxyDoor door() {
        return door;
    }
}
