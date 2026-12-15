package com.uxplima.auth.adapter.outbound;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

import com.uxplima.auth.adapter.outbound.premium.PremiumSource;
import com.uxplima.auth.domain.hash.HashAlgorithm;
import com.uxplima.auth.domain.network.AfterLogin;
import com.uxplima.auth.domain.network.Balance;
import com.uxplima.auth.domain.network.Destinations;
import com.uxplima.auth.domain.network.Route;
import com.uxplima.auth.domain.password.CharClass;
import com.uxplima.auth.domain.premium.ConflictStrategy;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.premium.HostPatterns;
import com.uxplima.auth.domain.premium.NameOwnership;
import com.uxplima.auth.domain.premium.NameRule;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.auth.domain.premium.WhenUnknown;
import com.uxplima.auth.domain.state.AuthMethod;

public final class AuthSettings {

    public static final int BCRYPT_BYTES = 72;

    private AuthSettings() {}

    public record Names(
            String pattern, int minLength, int maxLength, List<String> blocked, boolean reconnectFromSameAddress) {
        public Names {
            Objects.requireNonNull(pattern, "pattern");
            blocked = List.copyOf(Objects.requireNonNull(blocked, "blocked"));
        }
    }

    public record Premium(
            List<PremiumSource> sources,
            Duration keepAnswers,
            int mojangCap,
            Duration timeout,
            Map<PremiumSource, String> addresses) {
        public Premium {
            sources = List.copyOf(Objects.requireNonNull(sources, "sources"));
            Objects.requireNonNull(keepAnswers, "keepAnswers");
            Objects.requireNonNull(timeout, "timeout");
            addresses = Map.copyOf(Objects.requireNonNull(addresses, "addresses"));
        }

        public String address(PremiumSource source) {
            return addresses.getOrDefault(Objects.requireNonNull(source, "source"), source.shippedAddress());
        }
    }

    public record Ownership(
            NameRule rule,
            WhenUnknown whenUnknown,
            Duration failedMemory,
            Duration claimMemory,
            List<String> premiumDomains,
            List<String> crackedDomains,
            UuidScheme uuidScheme,
            ConflictStrategy conflict,
            String renameMark,
            DomainMark crackedMark,
            boolean passwordFallback,
            int lookupsPerAddress) {
        public Ownership {
            Objects.requireNonNull(uuidScheme, "uuidScheme");
            Objects.requireNonNull(conflict, "conflict");
            Objects.requireNonNull(renameMark, "renameMark");
            Objects.requireNonNull(crackedMark, "crackedMark");
            Objects.requireNonNull(rule, "rule");
            Objects.requireNonNull(whenUnknown, "whenUnknown");
            Objects.requireNonNull(failedMemory, "failedMemory");
            Objects.requireNonNull(claimMemory, "claimMemory");
            premiumDomains = List.copyOf(Objects.requireNonNull(premiumDomains, "premiumDomains"));
            crackedDomains = List.copyOf(Objects.requireNonNull(crackedDomains, "crackedDomains"));
        }

        public List<String> warnings() {
            if (rule == NameRule.STRICT && whenUnknown == WhenUnknown.CRACKED) {
                return List.of("ownership.when-every-source-fails is cracked under the strict rule. A new name no"
                        + " premium source could look up is refused instead, so a cracked player cannot take a paid"
                        + " name while the sources are down or Mojang's cap is spent. Write refuse, or premium, in"
                        + " ownership.conf to say so.");
            }
            return List.of();
        }

        public NameOwnership decision() {
            return new NameOwnership(
                    rule,
                    whenUnknown,
                    new HostPatterns(premiumDomains),
                    new HostPatterns(crackedDomains),
                    passwordFallback);
        }
    }

    public enum WaitIn {
        SERVER,
        LIMBO
    }

    public record Routing(
            List<String> authServers,
            List<String> lobbies,
            Balance balance,
            AfterLogin afterLogin,
            List<Route> byDomain) {
        public Routing {
            authServers = List.copyOf(Objects.requireNonNull(authServers, "authServers"));
            lobbies = List.copyOf(Objects.requireNonNull(lobbies, "lobbies"));
            Objects.requireNonNull(balance, "balance");
            Objects.requireNonNull(afterLogin, "afterLogin");
            byDomain = List.copyOf(Objects.requireNonNull(byDomain, "byDomain"));
        }

        public Destinations destinations(RandomGenerator random) {
            return new Destinations(balance, afterLogin, lobbies, byDomain, random);
        }
    }

    public record Bedrock(boolean autoLogin) {}

    public record Network(
            boolean enabled,
            String secret,
            String serverName,
            Duration claimFor,
            List<String> allowedCommands,
            Routing routing,
            WaitIn waitIn,
            String limboFile,
            Spot limboSpawn,
            Redis redis) {
        public Network {
            Objects.requireNonNull(secret, "secret");
            Objects.requireNonNull(serverName, "serverName");
            Objects.requireNonNull(claimFor, "claimFor");
            allowedCommands = List.copyOf(Objects.requireNonNull(allowedCommands, "allowedCommands"));
            Objects.requireNonNull(routing, "routing");
            Objects.requireNonNull(waitIn, "waitIn");
            Objects.requireNonNull(limboFile, "limboFile");
            Objects.requireNonNull(limboSpawn, "limboSpawn");
            Objects.requireNonNull(redis, "redis");
            if (enabled && secret.isBlank()) {
                throw new IllegalArgumentException("network.enabled is true and network.secret is empty. The proxy"
                        + " writes the secret into its own data folder on its first start: copy it here.");
            }
        }

        @Override
        public String toString() {
            return "Network[enabled=" + enabled + ", serverName=" + serverName + ", claimFor=" + claimFor + "]";
        }
    }

    public record Redis(String uri, String channel) {
        public Redis {
            Objects.requireNonNull(uri, "uri");
            Objects.requireNonNull(channel, "channel");
            if (channel.isBlank()) {
                throw new IllegalArgumentException("network.redis.channel is empty. Name the channel every member"
                        + " of this network listens on.");
            }
        }

        public boolean on() {
            return !uri.isBlank();
        }

        @Override
        public String toString() {
            return "Redis[on=" + on() + ", channel=" + channel + "]";
        }
    }

    public record Spot(double x, double y, double z, float yaw, float pitch) {}

    public record Place(String world, double x, double y, double z, float yaw, float pitch) {
        public Place {
            Objects.requireNonNull(world, "world");
        }
    }

    public record Spots(Optional<Place> loginSpot, boolean rescue, int rescueReach) {
        public Spots {
            Objects.requireNonNull(loginSpot, "loginSpot");
            if (rescueReach < 1) {
                throw new IllegalArgumentException("location.rescue-reach must be at least 1, not " + rescueReach);
            }
        }
    }

    public record PasswordLists(String commonFile, boolean breachCheck) {
        public PasswordLists {
            Objects.requireNonNull(commonFile, "commonFile");
        }
    }

    public record Passwords(
            int minLength,
            int maxLength,
            String allowed,
            Set<CharClass> required,
            boolean confirmOnRegister,
            boolean oldOnChange,
            int maxAttempts,
            boolean screenLogins) {
        public Passwords {
            Objects.requireNonNull(allowed, "allowed");
            required = Set.copyOf(Objects.requireNonNull(required, "required"));
            if (maxAttempts < 1) {
                throw new IllegalArgumentException("passwords.max-attempts must be at least 1, got: " + maxAttempts);
            }
        }
    }

    public record HashSettings(
            HashAlgorithm algorithm,
            int argon2MemoryKib,
            int argon2Iterations,
            int argon2Parallelism,
            int bcryptCost,
            int pbkdf2Iterations) {
        public HashSettings {
            Objects.requireNonNull(algorithm, "algorithm");
        }
    }

    public record Lane(int threads, int maxThreads, int queue) {
        public Lane {
            if (threads < 1 || maxThreads < threads || queue < 1) {
                throw new IllegalArgumentException("lane needs threads of at least 1, max-threads no lower than"
                        + " threads, and a queue of at least 1; got " + threads + ", " + maxThreads + ", " + queue);
            }
        }
    }

    public record Hold(
            boolean movement,
            boolean chat,
            boolean commands,
            List<String> allowedCommands,
            boolean blocks,
            boolean interact,
            boolean inventory,
            boolean damage,
            boolean vehicles,
            boolean portals,
            boolean teleports,
            boolean hidePlayers,
            boolean blindness,
            boolean hideInventory,
            boolean hideStats) {
        public Hold {
            allowedCommands = List.copyOf(Objects.requireNonNull(allowedCommands, "allowedCommands"));
        }
    }

    public record Timeouts(Duration register, Duration login, Duration reminder) {
        public Timeouts {
            Objects.requireNonNull(register, "register");
            Objects.requireNonNull(login, "login");
            Objects.requireNonNull(reminder, "reminder");
        }
    }

    public enum Moment {
        JOIN_UNREGISTERED("join-unregistered"),
        JOIN_REGISTERED("join-registered"),
        JOIN_CODE("join-code"),
        REMINDER_REGISTER("reminder-register"),
        REMINDER_LOGIN("reminder-login"),
        REMINDER_CODE("reminder-code"),
        WRONG_PASSWORD("wrong-password"),
        REGISTERED("registered"),
        LOGGED_IN("logged-in"),
        LOGGED_IN_PASSWORD("logged-in-password"),
        LOGGED_IN_PREMIUM("logged-in-premium"),
        LOGGED_IN_BEDROCK("logged-in-bedrock"),
        LOGGED_IN_SESSION("logged-in-session"),
        LOGGED_IN_FORCED("logged-in-forced"),
        CONFLICT("conflict"),
        TIMEOUT("timeout"),
        TOO_MANY_ATTEMPTS("too-many-attempts"),
        BANNED("banned"),
        LOGGED_OUT("logged-out"),
        PASSWORD_CHANGED("password-changed");

        private final String key;

        Moment(String key) {
            this.key = key;
        }

        public String key() {
            return key;
        }

        public static Optional<Moment> afterLogin(AuthMethod method) {
            return switch (Objects.requireNonNull(method, "method")) {
                case PASSWORD -> Optional.of(LOGGED_IN_PASSWORD);
                case PREMIUM -> Optional.of(LOGGED_IN_PREMIUM);
                case BEDROCK -> Optional.of(LOGGED_IN_BEDROCK);
                case SESSION -> Optional.of(LOGGED_IN_SESSION);
                case FORCED -> Optional.of(LOGGED_IN_FORCED);
                case REGISTERED, NETWORK, NETWORK_SESSION -> Optional.empty();
            };
        }
    }

    public record Effects(Map<Moment, List<String>> lists) {
        public Effects {
            Objects.requireNonNull(lists, "lists");
            Map<Moment, List<String>> copy = new EnumMap<>(Moment.class);
            lists.forEach((moment, lines) -> copy.put(moment, List.copyOf(lines)));
            lists = Map.copyOf(copy);
        }

        public List<String> of(Moment moment) {
            return lists.getOrDefault(Objects.requireNonNull(moment, "moment"), List.of());
        }
    }
}
