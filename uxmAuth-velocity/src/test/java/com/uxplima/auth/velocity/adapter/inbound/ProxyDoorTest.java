package com.uxplima.auth.velocity.adapter.inbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Proxy;
import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import com.uxplima.auth.application.ReadTheName;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Disputes;
import com.uxplima.auth.application.premium.AtTheDoor;
import com.uxplima.auth.application.premium.LetPremiumIn;
import com.uxplima.auth.application.premium.Moves;
import com.uxplima.auth.application.premium.NameMemory;
import com.uxplima.auth.application.premium.PremiumLookup;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.ConflictStrategy;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.premium.HostPatterns;
import com.uxplima.auth.domain.premium.NameOwnership;
import com.uxplima.auth.domain.premium.NameRule;
import com.uxplima.auth.domain.premium.PremiumAnswer;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.auth.domain.premium.WhenUnknown;
import com.velocitypowered.api.util.GameProfile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

class ProxyDoorTest {

    private static final Instant NOW = Instant.parse("2030-01-01T12:00:00Z");
    private static final InetSocketAddress REMOTE = new InetSocketAddress("203.0.113.7", 40000);

    private final Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
    private final Map<UUID, Account> stored = new ConcurrentHashMap<>();
    private final GameProfile typed = GameProfile.forOfflinePlayer("Steve");

    @ParameterizedTest
    @EnumSource(UuidScheme.class)
    void aPlayerWhoRegistersInTheWaitingWorldKeepsTheirId(UuidScheme scheme) {
        ProxyDoor door = door(scheme);
        door.preLogin("Steve", REMOTE, "play.example.org");
        GameProfile waiting = door.profile(typed, false, REMOTE);
        register(waiting.getId());

        assertThat(door.profile(typed, false, REMOTE).getId()).isEqualTo(waiting.getId());
    }

    @Test
    void anIdAnotherAccountHoldsIsStillNotGivenOut() {
        ProxyDoor door = door(UuidScheme.KEEP_FIRST);
        stored.put(typed.getId(), account(typed.getId(), "Alex"));
        door.preLogin("Steve", REMOTE, "play.example.org");

        assertThat(door.profile(typed, false, REMOTE).getId()).isNotEqualTo(typed.getId());
    }

    private void register(UUID id) {
        stored.put(id, account(id, "Steve"));
    }

    private static Account account(UUID id, String name) {
        return new Account(id, new PlayerName(name), AccountKind.CRACKED, null, null, NOW, "203.0.113.7", null, null);
    }

    private ProxyDoor door(UuidScheme scheme) {
        AccountRepository accounts = AccountRepository.class.cast(Proxy.newProxyInstance(
                AccountRepository.class.getClassLoader(),
                new Class<?>[] {AccountRepository.class},
                (proxy, method, args) -> switch (method.getName()) {
                    case "findById" -> Optional.ofNullable(stored.get(args[0]));
                    case "findByName" ->
                        stored.values().stream()
                                .filter(account -> account.name().equals(args[0]))
                                .findFirst();
                    default -> Optional.empty();
                }));
        Disputes disputes = Disputes.class.cast(Proxy.newProxyInstance(
                Disputes.class.getClassLoader(),
                new Class<?>[] {Disputes.class},
                (proxy, method, args) -> Optional.empty()));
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
                                NameRule.AUTOMATIC,
                                WhenUnknown.CRACKED,
                                new HostPatterns(List.of()),
                                new HostPatterns(List.of())),
                        new NameMemory(() -> Duration.ofMinutes(5), clock),
                        new NameMemory(() -> Duration.ofMinutes(10), clock),
                        new NameMemory(() -> Duration.ofMinutes(10), clock),
                        disputes),
                new LetPremiumIn(accounts, disputes, () -> ConflictStrategy.RENAME, () -> "_", scheme, clock),
                new Moves(accounts),
                new ReadTheName(accounts, () -> policy, () -> 5),
                () -> {
                    throw new UnsupportedOperationException(DomainMark.class.getName());
                },
                scheme,
                clock);
    }
}
