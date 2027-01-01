package com.uxplima.auth.velocity.adapter.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.regex.Pattern;

import com.uxplima.auth.adapter.outbound.DoorWords;
import com.uxplima.auth.application.ReadTheName;
import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Disputes;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.application.premium.AtTheDoor;
import com.uxplima.auth.application.premium.LetPremiumIn;
import com.uxplima.auth.application.premium.Moves;
import com.uxplima.auth.application.premium.NameMemory;
import com.uxplima.auth.application.premium.PremiumLookup;
import com.uxplima.auth.application.protection.Admission;
import com.uxplima.auth.application.protection.Remember;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.factor.TotpSecret;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.premium.ConflictStrategy;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.premium.HostPatterns;
import com.uxplima.auth.domain.premium.NameOwnership;
import com.uxplima.auth.domain.premium.NameRule;
import com.uxplima.auth.domain.premium.PremiumAnswer;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.auth.domain.premium.WhenUnknown;
import com.uxplima.auth.domain.protection.SharedAddresses;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.velocity.adapter.MemorySessions;
import com.uxplima.auth.velocity.adapter.Stub;
import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import com.velocitypowered.api.event.connection.DisconnectEvent;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.util.GameProfile;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.helpers.NOPLogger;

class DoorListenerTest {

    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final InetSocketAddress REMOTE = new InetSocketAddress("203.0.113.7", 40000);
    private static final String HOST = "play.example.org";

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final Map<UUID, Account> stored = new HashMap<>();
    private final MemorySessions remembered = new MemorySessions();
    private final Set<UUID> closed = new HashSet<>();
    private final Map<UUID, Player> online = new HashMap<>();
    private final List<String> asked = new ArrayList<>();
    private final ProxySessions sessions = new ProxySessions();

    private final List<String> recorded = new ArrayList<>();

    private BooleanSupplier vouches = () -> true;
    private Predicate<UUID> closedLookup = closed::contains;
    private Vouching vouching = new Vouching(
            (player, account, name) -> {
                asked.add(name);
                return vouches.getAsBoolean();
            },
            account -> closedLookup.test(account),
            (account, address) -> recorded.add(account + " " + address));
    private boolean connected = true;
    private boolean owesACode;
    private NameRule rule = NameRule.AUTOMATIC;

    @Test
    void aVouchedPlayerIsInWithoutWaiting() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));

        login(door(), "Steve");

        assertThat(sessions.nextStanding(steve.id())).contains(new Claim.LoggedIn(AuthMethod.FORCED));
        assertThat(asked).containsExactly("Steve");
    }

    @Test
    void aVouchedPlayerSkipsTheWaitingWorldAndIsAskedAboutOnce() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        DoorListener door = door();

        assertThat(settleEarly(door, "Steve")).isInstanceOf(DoorListener.Early.Free.class);
        loginAgain(door, "Steve");

        assertThat(sessions.way(steve.id())).contains(AuthMethod.FORCED);
        assertThat(asked).containsExactly("Steve");
    }

    @Test
    void aPlayerNobodyVouchesForWaits() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> false;

        login(door(), "Steve");

        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
        assertThat(asked).containsExactly("Steve");
    }

    @Test
    void aPlayerNobodyVouchesForWaitsInTheWaitingWorld() {
        register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> false;

        assertThat(settleEarly(door(), "Steve")).isInstanceOf(DoorListener.Early.Waits.class);
    }

    @Test
    void aRememberedSessionStillResumesWhenNobodyVouches() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        remembered.hold(steve.id());
        vouches = () -> false;

        login(door(), "Steve");

        assertThat(sessions.way(steve.id())).contains(AuthMethod.SESSION);
    }

    @Test
    void aNameWithNoAccountIsNotAskedAboutAndRegisters() {
        DoorListener door = door();

        assertThat(settleEarly(door, "Steve")).isInstanceOf(DoorListener.Early.Waits.class);

        assertThat(asked).isEmpty();
    }

    @Test
    void anotherSpellingOfTheNameIsNotAskedAbout() {
        DoorListener door = door();
        Player steve = arrive(door, "Steve");
        stored.put(steve.getUniqueId(), account(steve.getUniqueId(), "steve", new PasswordHash("$2a$04$hash")));

        door.login(new LoginEvent(steve, ""));

        assertThat(sessions.waitsAtTheProxy(steve.getUniqueId())).isTrue();
        assertThat(asked).isEmpty();
    }

    @Test
    void anotherSpellingOfAnAccountIsStillTurnedAwayAtTheDoor() {
        register("steve", new PasswordHash("$2a$04$hash"));

        assertThat(door().door().preLogin("Steve", REMOTE, HOST)).isInstanceOf(ProxyDoor.Gate.BadName.class);
        assertThat(asked).isEmpty();
    }

    @Test
    void anAccountWithNoPasswordIsNotAskedAbout() {
        Account steve = register("Steve", null);

        login(door(), "Steve");

        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
        assertThat(asked).isEmpty();
    }

    @Test
    void aVouchForAClosedAccountCountsForNobody() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        closed.add(steve.id());

        login(door(), "Steve");

        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
    }

    @Test
    void aVouchWhoseAccountCannotBeLookedUpCountsForNobody() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        closedLookup = account -> {
            throw new IllegalStateException("the website is gone");
        };

        login(door(), "Steve");

        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
    }

    @Test
    void noAccountIsLookedUpAgainWhenNobodyVouches() {
        register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> false;
        List<UUID> lookedUp = new ArrayList<>();
        closedLookup = lookedUp::add;

        login(door(), "Steve");

        assertThat(lookedUp).isEmpty();
    }

    @Test
    void aVouchedPlayerStillOwesTheCode() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        owesACode = true;

        login(door(), "Steve");

        assertThat(sessions.nextStanding(steve.id())).contains(new Claim.Code(AuthMethod.FORCED));
    }

    @Test
    void aVouchedPlayerWhoOwesTheCodeTypesItInTheWaitingWorld() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        owesACode = true;

        assertThat(settleEarly(door(), "Steve")).isInstanceOf(DoorListener.Early.Waits.class);
        assertThat(sessions.passed(steve.id())).contains(AuthMethod.FORCED);
    }

    @Test
    void aVouchThatFailsLeavesThePlayerWaiting() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> {
            throw new IllegalStateException("the listener broke");
        };

        login(door(), "Steve");

        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aPlayerWhoLeftWhileTheListenersAnsweredIsNotLoggedIn(boolean vouched) {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        remembered.hold(steve.id());
        vouches = () -> {
            connected = false;
            return vouched;
        };

        login(door(), "Steve");

        assertThat(sessions.loggedIn(steve.id())).isFalse();
    }

    @Test
    void aPlayerWhoLeftBeforeTheWaitingWorldLeavesNothingToTheNextConnection() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        remembered.hold(steve.id());
        DoorListener door = door();
        vouches = () -> {
            connected = false;
            door.left(new DisconnectEvent(
                    player(GameProfile.forOfflinePlayer("Steve")),
                    DisconnectEvent.LoginStatus.CANCELLED_BY_USER_BEFORE_COMPLETE));
            return true;
        };
        assertThat(settleEarly(door, "Steve")).isInstanceOf(DoorListener.Early.Taken.class);
        assertThat(sessions.loggedIn(steve.id())).isFalse();

        connected = true;
        remembered.forget(steve.id());
        vouches = () -> false;
        LoginEvent next = login(door, "Steve");

        assertThat(next.getResult().isAllowed()).isTrue();
        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();
        assertThat(asked).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void aConnectionWhoseNameWasTakenMeanwhileIsTurnedAway(boolean vouched) {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        remembered.hold(steve.id());
        vouches = () -> {
            online.put(steve.id(), player(GameProfile.forOfflinePlayer("Steve")));
            return vouched;
        };

        LoginEvent event = login(door(), "Steve");

        assertThat(event.getResult().isAllowed()).isFalse();
        assertThat(sessions.loggedIn(steve.id())).isFalse();
    }

    @Test
    void aConnectionWhoseNameWasTakenMeanwhileIsTurnedAwayFromTheWaitingWorld() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> {
            online.put(steve.id(), player(GameProfile.forOfflinePlayer("Steve")));
            return true;
        };
        DoorListener door = door();

        assertThat(settleEarly(door, "Steve")).isInstanceOf(DoorListener.Early.Taken.class);
        assertThat(loginAgain(door, "Steve").getResult().isAllowed()).isFalse();
        assertThat(asked).hasSize(1);
    }

    @Test
    void anUnvouchedConnectionDoesNotInheritTheLoginOfTheVouchedOne() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouches = () -> {
            sessions.loggedIn(steve.id(), AuthMethod.FORCED);
            online.put(steve.id(), player(GameProfile.forOfflinePlayer("Steve")));
            return false;
        };

        LoginEvent event = login(door(), "Steve");

        assertThat(event.getResult().isAllowed()).isFalse();
        assertThat(sessions.way(steve.id())).contains(AuthMethod.FORCED);
    }

    @Test
    void aVouchIsNotGivenToTheConnectionThatIsAlreadyOnline() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        DoorListener door = door();
        vouches = () -> false;
        LoginEvent other = login(door, "Steve");
        online.put(steve.id(), other.getPlayer());
        vouches = () -> true;

        LoginEvent event = login(door, "Steve");

        assertThat(event.getResult().isAllowed()).isFalse();
        assertThat(sessions.loggedIn(steve.id())).isFalse();
    }

    @Test
    void aVouchedLoginIsRecorded() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));

        login(door(), "Steve");

        assertThat(recorded).containsExactly(steve.id() + " 203.0.113.7");
    }

    @Test
    void aConnectionWhoseNameWasTakenWhileTheLoginWasRecordedIsTurnedAway() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouching = new Vouching(
                (player, account, name) -> true,
                closed::contains,
                (account, address) -> online.put(account, player(GameProfile.forOfflinePlayer("Steve"))));

        LoginEvent event = login(door(), "Steve");

        assertThat(event.getResult().isAllowed()).isFalse();
        assertThat(sessions.loggedIn(steve.id())).isFalse();
    }

    @Test
    void aVouchedLoginThatOwesTheCodeIsNotRecordedYet() {
        register("Steve", new PasswordHash("$2a$04$hash"));
        owesACode = true;

        login(door(), "Steve");

        assertThat(recorded).isEmpty();
    }

    @Test
    void aVouchedPlayerIsInEvenWhenTheLoginCannotBeRecorded() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouching = new Vouching((player, account, name) -> true, closed::contains, (account, address) -> {
            throw new IllegalStateException("the database is gone");
        });

        assertThat(settleEarly(door(), "Steve")).isInstanceOf(DoorListener.Early.Free.class);
        assertThat(sessions.way(steve.id())).contains(AuthMethod.FORCED);
    }

    @Test
    void withoutVouchingAPlayerWaitsAndASessionResumes() {
        Account steve = register("Steve", new PasswordHash("$2a$04$hash"));
        vouching = Vouching.NONE;

        login(door(), "Steve");
        assertThat(sessions.waitsAtTheProxy(steve.id())).isTrue();

        remembered.hold(steve.id());
        login(door(), "Steve");
        assertThat(sessions.way(steve.id())).contains(AuthMethod.SESSION);
        assertThat(recorded).isEmpty();
    }

    @Test
    void aPremiumPlayerIsNotAskedAbout() {
        UUID mojang = UUID.randomUUID();
        Account notch = new Account(
                mojang, new PlayerName("Notch"), AccountKind.PREMIUM, mojang, null, NOW, "203.0.113.7", null, null);
        stored.put(mojang, notch);
        DoorListener door = door();
        assertThat(door.door().preLogin("Notch", REMOTE, HOST)).isInstanceOf(ProxyDoor.Gate.Online.class);
        GameProfile proved = door.door().profile(new GameProfile(mojang, "Notch", List.of()), true, REMOTE);

        door.login(new LoginEvent(player(proved), ""));

        assertThat(sessions.way(mojang)).contains(AuthMethod.PREMIUM);
        assertThat(asked).isEmpty();
    }

    @Test
    void aMarkedNameIsAskedAboutAsTheAccountIsCalled() {
        rule = NameRule.DOMAIN;
        Account marked = register("Steve_", new PasswordHash("$2a$04$hash"));

        settleEarly(door(), "Steve");

        assertThat(asked).containsExactly("Steve_");
        assertThat(sessions.way(marked.id())).contains(AuthMethod.FORCED);
    }

    private LoginEvent login(DoorListener door, String name) {
        LoginEvent event = new LoginEvent(arrive(door, name), "");
        door.login(event);
        return event;
    }

    private LoginEvent loginAgain(DoorListener door, String name) {
        GameProfile profile = door.door().profile(GameProfile.forOfflinePlayer(name), false, REMOTE);
        LoginEvent event = new LoginEvent(player(profile), "");
        door.login(event);
        return event;
    }

    private DoorListener.Early settleEarly(DoorListener door, String name) {
        assertThat(door.door().preLogin(name, REMOTE, HOST)).isInstanceOf(ProxyDoor.Gate.Offline.class);
        return door.settleEarly(player(GameProfile.forOfflinePlayer(name)), profile -> false);
    }

    private Player arrive(DoorListener door, String name) {
        assertThat(door.door().preLogin(name, REMOTE, HOST)).isInstanceOf(ProxyDoor.Gate.Offline.class);
        return player(door.door().profile(GameProfile.forOfflinePlayer(name), false, REMOTE));
    }

    private Player player(GameProfile profile) {
        return Stub.of(Player.class, (method, args) -> switch (method) {
            case "getUniqueId" -> profile.getId();
            case "getUsername" -> profile.getName();
            case "getGameProfile" -> profile;
            case "getRemoteAddress" -> REMOTE;
            case "getVirtualHost" -> Optional.of(InetSocketAddress.createUnresolved(HOST, 25565));
            case "isActive" -> connected;
            default -> throw new UnsupportedOperationException(method);
        });
    }

    private Account register(String name, @Nullable PasswordHash password) {
        Account account = account(UUID.randomUUID(), name, password);
        stored.put(account.id(), account);
        return account;
    }

    private static Account account(UUID id, String name, @Nullable PasswordHash password) {
        return new Account(
                id, new PlayerName(name), AccountKind.CRACKED, null, password, NOW, "203.0.113.7", null, null);
    }

    private DoorListener door() {
        AccountRepository accounts = Stub.of(AccountRepository.class, (method, args) -> switch (method) {
            case "findById" -> Optional.ofNullable(stored.get(args[0]));
            case "findByName" ->
                stored.values().stream()
                        .filter(account -> account.name().key().equals(((PlayerName) args[0]).key()))
                        .findFirst();
            case "findByPremiumId" ->
                stored.values().stream()
                        .filter(account -> args[0].equals(account.premiumId()))
                        .findFirst();
            case "recordLogin" -> null;
            default -> Optional.empty();
        });
        Messages messages = new Messages(
                new MessageCatalog(Map.of(Locale.ENGLISH, MessageCatalog.defaults(Keys.class)), Locale.ENGLISH),
                LocaleSource.ofDefault(Locale.ENGLISH));
        return new DoorListener(
                proxyDoor(accounts),
                Admission.none(),
                new Remember(
                        remembered,
                        () -> new Remember.Settings(Remember.Mode.EVERYONE, Duration.ofDays(1)),
                        SharedAddresses::none,
                        clock::instant),
                accounts::findById,
                sessions,
                new DoorWords(messages),
                NOPLogger.NOP_LOGGER,
                secondStep(),
                id -> Optional.ofNullable(online.get(id)),
                new Waiters(clock, () -> Duration.ofMinutes(3)),
                vouching);
    }

    private SecondStep secondStep() {
        return new SecondStep(
                Stub.of(
                        Factors.class,
                        (method, args) -> owesACode
                                ? Optional.of(new Factors.App(new TotpSecret(new byte[20]), -1))
                                : Optional.empty()),
                Stub.of(Emails.class, (method, args) -> false),
                () -> new SecondStep.Settings(true, true, 3),
                account -> {});
    }

    private ProxyDoor proxyDoor(AccountRepository accounts) {
        Disputes disputes = Stub.of(Disputes.class, (method, args) -> Optional.empty());
        NamePolicy policy = new NamePolicy(Pattern.compile("[A-Za-z0-9_]+"), 3, 16, List.of());
        return new ProxyDoor(
                new AtTheDoor(
                        accounts,
                        () -> policy,
                        new PremiumLookup(
                                () -> List.of(name -> new PremiumAnswer.Cracked()),
                                () -> Duration.ofMinutes(30),
                                clock),
                        () -> new NameOwnership(
                                rule,
                                WhenUnknown.CRACKED,
                                new HostPatterns(List.of("premium.example.org")),
                                new HostPatterns(List.of())),
                        new NameMemory(() -> Duration.ofMinutes(5), clock),
                        new NameMemory(() -> Duration.ofMinutes(10), clock),
                        new NameMemory(() -> Duration.ofMinutes(10), clock),
                        disputes),
                new LetPremiumIn(
                        accounts, disputes, () -> ConflictStrategy.RENAME, () -> "_", UuidScheme.KEEP_FIRST, clock),
                new Moves(accounts),
                new ReadTheName(accounts, () -> policy, () -> 5),
                () -> new DomainMark("_", false),
                UuidScheme.KEEP_FIRST,
                clock);
    }
}
