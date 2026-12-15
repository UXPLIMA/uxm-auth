package com.uxplima.auth.application.factor;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.domain.factor.BackupCodes;
import com.uxplima.auth.domain.factor.Totp;
import com.uxplima.auth.domain.factor.TotpSecret;
import com.uxplima.auth.domain.name.PlayerName;

public final class SetUpTotp {

    public record Settings(String issuer, String label, Totp totp, Duration setupTime, BackupCodes backup) {
        public Settings {
            Objects.requireNonNull(issuer, "issuer");
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(totp, "totp");
            Objects.requireNonNull(setupTime, "setupTime");
            Objects.requireNonNull(backup, "backup");
            if (issuer.isBlank()) {
                throw new IllegalArgumentException("second-factor.issuer must not be empty");
            }
            if (label.isBlank()) {
                throw new IllegalArgumentException("second-factor.label must not be empty");
            }
            if (setupTime.isNegative() || setupTime.isZero()) {
                throw new IllegalArgumentException("second-factor.setup-minutes must be at least 1");
            }
        }
    }

    public sealed interface Outcome {
        record Started(TotpSecret secret, String link) implements Outcome {
            public Started {
                Objects.requireNonNull(secret, "secret");
                Objects.requireNonNull(link, "link");
            }
        }

        record On(List<String> backupCodes) implements Outcome {
            public On {
                backupCodes = List.copyOf(backupCodes);
            }
        }

        record NewCodes(List<String> codes) implements Outcome {
            public NewCodes {
                codes = List.copyOf(codes);
            }
        }

        record Off() implements Outcome {}

        record Wrong() implements Outcome {}

        record Banned(Duration time) implements Outcome {
            public Banned {
                Objects.requireNonNull(time, "time");
            }
        }

        record NothingStarted() implements Outcome {}

        record AlreadyOn() implements Outcome {}

        record NotOn() implements Outcome {}
    }

    private record Pending(TotpSecret secret, Instant until) {}

    private final Map<UUID, Pending> pending = new ConcurrentHashMap<>();
    private final Factors factors;
    private final FactorCheck check;
    private final Supplier<Settings> settings;
    private final LogIn.Failures failures;
    private final RandomGenerator random;
    private final Supplier<Instant> clock;

    public SetUpTotp(
            Factors factors,
            FactorCheck check,
            Supplier<Settings> settings,
            LogIn.Failures failures,
            RandomGenerator random,
            Supplier<Instant> clock) {
        this.factors = Objects.requireNonNull(factors, "factors");
        this.check = Objects.requireNonNull(check, "check");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.failures = Objects.requireNonNull(failures, "failures");
        this.random = Objects.requireNonNull(random, "random");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public boolean active(UUID account) {
        return factors.app(Objects.requireNonNull(account, "account")).isPresent();
    }

    public Outcome start(UUID account, PlayerName name) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(name, "name");
        if (active(account)) {
            return new Outcome.AlreadyOn();
        }
        Settings now = settings.get();
        TotpSecret secret = new TotpSecret(Totp.newSecret(random));
        Instant until = clock.get().plus(now.setupTime());
        pending.compute(account, (id, before) -> new Pending(secret, until));
        return new Outcome.Started(secret, link(now, secret, name));
    }

    public Outcome confirm(UUID account, String typed) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(typed, "typed");
        Instant now = clock.get();
        Pending waiting = pending.get(account);
        if (waiting == null || !waiting.until().isAfter(now)) {
            pending.compute(account, (id, before) -> before == waiting ? null : before);
            return new Outcome.NothingStarted();
        }
        OptionalLong step = settings.get().totp().verify(waiting.secret().bytes(), typed, now, -1);
        if (step.isEmpty() || !pending.remove(account, waiting)) {
            return step.isEmpty() ? new Outcome.Wrong() : new Outcome.NothingStarted();
        }
        factors.setApp(account, waiting.secret());
        factors.useStep(account, step.getAsLong());
        return new Outcome.On(check.newBackupCodes(account, random));
    }

    public Outcome off(UUID account, String typed, String address, String host) {
        return proven(account, typed, address, host).orElseGet(() -> {
            factors.removeApp(account);
            factors.setBackupCodes(account, List.of());
            return new Outcome.Off();
        });
    }

    public Outcome backup(UUID account, String typed, String address, String host) {
        return proven(account, typed, address, host)
                .orElseGet(() -> new Outcome.NewCodes(check.newBackupCodes(account, random)));
    }

    private Optional<Outcome> proven(UUID account, String typed, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(typed, "typed");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        if (!active(account)) {
            return Optional.of(new Outcome.NotOn());
        }
        if (check.appOrBackup(account, typed, clock.get())) {
            return Optional.empty();
        }
        return Optional.of(
                failures.failed(address, host).<Outcome>map(Outcome.Banned::new).orElseGet(Outcome.Wrong::new));
    }

    public void forget(UUID account) {
        pending.compute(Objects.requireNonNull(account, "account"), (id, before) -> null);
    }

    private static String link(Settings settings, TotpSecret secret, PlayerName name) {
        String issuer = encode(settings.issuer());
        String label = encode(settings.label().replace("{player}", name.value()));
        return "otpauth://totp/" + issuer + ":" + label + "?secret=" + secret.base32() + "&issuer=" + issuer
                + "&algorithm=SHA1&digits=" + settings.totp().digits() + "&period="
                + settings.totp().periodSeconds();
    }

    private static String encode(String text) {
        return URLEncoder.encode(text, StandardCharsets.UTF_8).replace("+", "%20");
    }
}
