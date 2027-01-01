package com.uxplima.auth.velocity.adapter.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

import net.kyori.adventure.audience.Audience;

import com.uxplima.auth.application.ChangePassword;
import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.ReadTheName;
import com.uxplima.auth.application.RegisterAccount;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.factor.ConfirmFactor;
import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.application.port.NetworkEvents;
import com.uxplima.auth.application.protection.Captchas;
import com.uxplima.auth.application.protection.Remember;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.factor.TotpSecret;
import com.uxplima.auth.domain.hash.BcryptHasher;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.password.PasswordPolicy;
import com.uxplima.auth.domain.protection.SharedAddresses;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.velocity.adapter.MemorySessions;
import com.uxplima.auth.velocity.adapter.Stub;
import com.uxplima.uxmlib.text.message.LocaleSource;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LimboVisitTest {

    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final HashingLane lane = new HashingLane(1, 1, 8);
    private final MemorySessions remembered = new MemorySessions();
    private final ProxySessions network = new ProxySessions();
    private final Account steve = new Account(
            UUID.randomUUID(),
            new PlayerName("Steve"),
            AccountKind.CRACKED,
            null,
            new PasswordHash("$2a$04$hash"),
            NOW,
            "203.0.113.7",
            null,
            null);

    @AfterEach
    void stopTheLane() {
        lane.close();
    }

    @ParameterizedTest
    @CsvSource({"FORCED, false", "SESSION, true", "PREMIUM, true"})
    void onlyALoginSomeoneVouchedForIsNotRememberedAfterTheCode(AuthMethod method, boolean kept) {
        network.code(steve.id(), method);
        LimboVisit visit = visit(method);
        visit.arrive();

        visit.said("/2fa 123456").join();

        assertThat(network.way(steve.id())).contains(method);
        assertThat(remembered.holds(steve.id())).isEqualTo(kept);
    }

    private LimboVisit visit(AuthMethod method) {
        return new LimboVisit(
                limbo(method),
                network,
                new Remember(
                        remembered,
                        () -> new Remember.Settings(Remember.Mode.EVERYONE, Duration.ofDays(1)),
                        SharedAddresses::none,
                        clock::instant),
                steve.id(),
                steve.name(),
                "203.0.113.7",
                "play.example.org",
                Audience.empty(),
                Stub.of(LimboVisit.Exit.class, (name, args) -> null),
                LimboVisit.Reach.NONE,
                () -> {});
    }

    private LimboLogin limbo(AuthMethod method) {
        AccountRepository accounts = Stub.of(AccountRepository.class, (name, args) -> Optional.of(steve));
        NamePolicy names = new NamePolicy(Pattern.compile("[A-Za-z0-9_]+"), 3, 16, List.of());
        Hashing hashing = new Hashing(new BcryptHasher(4), List.of());
        Sessions sessions = new Sessions();
        return new LimboLogin(
                new ReadTheName(accounts, () -> names, () -> 5),
                new LogIn(accounts, hashing, lane, sessions, clock),
                new RegisterAccount(accounts, hashing, lane, sessions, () -> PasswordPolicy.ANY, clock),
                new ChangePassword(
                        accounts,
                        hashing,
                        lane,
                        sessions,
                        () -> PasswordPolicy.ANY,
                        Stub.of(NetworkEvents.class, (name, args) -> null),
                        remembered),
                new Captchas(
                        () -> new Captchas.Settings(
                                Captchas.When.OFF, 3, 5, "ABC", Duration.ofHours(1), Captchas.JavaScreen.DIALOG),
                        new Random(7),
                        clock::instant),
                sessions,
                new Messages(
                        new MessageCatalog(Map.of(Locale.ENGLISH, MessageCatalog.defaults(Keys.class)), Locale.ENGLISH),
                        LocaleSource.ofDefault(Locale.ENGLISH)),
                new LimboLogin.Words(Set::of, Set::of, Set::of, Set::of, () -> Set.of("2fa")),
                () -> false,
                new SecondStep(
                        Stub.of(
                                Factors.class,
                                (name, args) -> Optional.of(new Factors.App(new TotpSecret(new byte[20]), -1))),
                        Stub.of(Emails.class, (name, args) -> false),
                        () -> new SecondStep.Settings(true, true, 3),
                        account -> {}),
                (id, code, address) -> lane.submit(
                        () -> new ConfirmFactor.Result.LoggedIn(new AuthState.Authenticated(steve, method))));
    }
}
