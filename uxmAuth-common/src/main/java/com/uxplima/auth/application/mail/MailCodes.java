package com.uxplima.auth.application.mail;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.application.port.MailSends;
import com.uxplima.auth.application.port.Mailer;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.hash.Verification;
import com.uxplima.auth.domain.mail.EmailAddress;
import com.uxplima.auth.domain.password.Password;
import org.jspecify.annotations.Nullable;

public final class MailCodes {

    public record Settings(Duration codeTime, int attempts, Duration cooldown, int codeLength, int perDay) {
        public Settings {
            Objects.requireNonNull(codeTime, "codeTime");
            Objects.requireNonNull(cooldown, "cooldown");
            if (codeTime.isNegative() || codeTime.isZero()) {
                throw new IllegalArgumentException("email.code-minutes must be at least 1");
            }
            if (attempts < 1) {
                throw new IllegalArgumentException("email.code-attempts must be at least 1, not " + attempts);
            }
            if (cooldown.isNegative()) {
                throw new IllegalArgumentException("email.cooldown-seconds must not be negative");
            }
            if (codeLength < 4 || codeLength > 10) {
                throw new IllegalArgumentException("email.code-length must be 4 to 10, not " + codeLength);
            }
            if (perDay < 1 || perDay > 1000) {
                throw new IllegalArgumentException("email.codes-per-day must be 1 to 1000, not " + perDay);
            }
        }
    }

    public sealed interface Issued {
        record Sent(EmailAddress to, Duration lasts) implements Issued {}

        record Cooldown(Duration left) implements Issued {}

        record Live(EmailAddress to) implements Issued {}

        record Off() implements Issued {}

        record Failed() implements Issued {}
    }

    public sealed interface Checked {
        record Right(EmailAddress to) implements Checked {}

        record Wrong(int attemptsLeft) implements Checked {}

        record Expired() implements Checked {}

        record NothingPending() implements Checked {}

        record TooManyAttempts() implements Checked {}

        record Banned(Duration lasts) implements Checked {}
    }

    private final Emails emails;
    private final MailSends sends;
    private final Mailer mailer;
    private final Hashing hashing;
    private final HashingLane lane;
    private final Supplier<Settings> settings;
    private final LogIn.Failures failures;
    private final RandomGenerator random;
    private final Supplier<Instant> clock;

    public MailCodes(
            Emails emails,
            MailSends sends,
            Mailer mailer,
            Hashing hashing,
            HashingLane lane,
            Supplier<Settings> settings,
            LogIn.Failures failures,
            RandomGenerator random,
            Supplier<Instant> clock) {
        this.emails = Objects.requireNonNull(emails, "emails");
        this.sends = Objects.requireNonNull(sends, "sends");
        this.mailer = Objects.requireNonNull(mailer, "mailer");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.failures = Objects.requireNonNull(failures, "failures");
        this.random = Objects.requireNonNull(random, "random");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public Duration codeTime() {
        return settings.get().codeTime();
    }

    @FunctionalInterface
    public interface Issuer {
        CompletableFuture<Issued> issue(
                UUID account,
                Emails.Purpose purpose,
                EmailAddress to,
                Mailer.Kind kind,
                Locale language,
                Map<String, String> values);
    }

    public CompletableFuture<Issued> issue(
            UUID account,
            Emails.Purpose purpose,
            EmailAddress to,
            Mailer.Kind kind,
            Locale language,
            Map<String, String> values) {
        return issue(account, purpose, to, kind, language, values, false, true);
    }

    public CompletableFuture<Issued> issueUncapped(
            UUID account,
            Emails.Purpose purpose,
            EmailAddress to,
            Mailer.Kind kind,
            Locale language,
            Map<String, String> values) {
        return issue(account, purpose, to, kind, language, values, false, false);
    }

    public CompletableFuture<Issued> issueUnlessLive(
            UUID account,
            Emails.Purpose purpose,
            EmailAddress to,
            Mailer.Kind kind,
            Locale language,
            Map<String, String> values) {
        return issue(account, purpose, to, kind, language, values, true, true);
    }

    private CompletableFuture<Issued> issue(
            UUID account,
            Emails.Purpose purpose,
            EmailAddress to,
            Mailer.Kind kind,
            Locale language,
            Map<String, String> values,
            boolean keepLive,
            boolean capped) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(to, "to");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(language, "language");
        Map<String, String> filled = new HashMap<>(Objects.requireNonNull(values, "values"));
        Settings now = settings.get();
        String code = digits(now.codeLength());
        return lane.submit(() -> stored(account, purpose, to, code, now, keepLive, capped))
                .thenCompose(stored -> {
                    if (stored.isPresent()) {
                        return CompletableFuture.completedFuture(stored.get());
                    }
                    filled.put("code", code);
                    filled.put("minutes", String.valueOf(now.codeTime().toMinutes()));
                    return mailer.send(kind, to, language, filled)
                            .thenApply(sent -> sent(account, purpose, to, sent, now));
                });
    }

    private Optional<Issued> stored(
            UUID account,
            Emails.Purpose purpose,
            EmailAddress to,
            String code,
            Settings now,
            boolean keepLive,
            boolean capped) {
        Instant at = clock.get();
        if (keepLive) {
            Optional<Emails.Code> out =
                    emails.code(account, purpose).filter(live -> live.expires().isAfter(at) && live.attemptsLeft() > 0);
            if (out.isPresent()) {
                return Optional.of(new Issued.Live(out.get().to()));
            }
        }
        Duration wait = counted(account, purpose, at, now, capped);
        if (!wait.isZero()) {
            return Optional.of(new Issued.Cooldown(wait));
        }
        PasswordHash hash = hash(code);
        AtomicReference<@Nullable Issued> refused = new AtomicReference<>();
        emails.changeCode(account, purpose, before -> {
            refused.set(refusal(before, at, now, keepLive));
            if (refused.get() != null) {
                return before;
            }
            return Optional.of(new Emails.Code(to, hash, at.plus(now.codeTime()), now.attempts(), at));
        });
        return Optional.ofNullable(refused.get());
    }

    private Duration counted(UUID account, Emails.Purpose purpose, Instant at, Settings now, boolean capped) {
        int cap = purpose == Emails.Purpose.LOGIN || !capped ? Integer.MAX_VALUE : now.perDay();
        AtomicReference<Duration> wait = new AtomicReference<>(Duration.ZERO);
        sends.change(account, purpose, before -> {
            Duration left = before.waitAt(at, now.cooldown(), cap);
            wait.set(left);
            return left.isZero() ? before.sentAt(at) : before;
        });
        return Objects.requireNonNull(wait.get(), "wait");
    }

    private static @Nullable Issued refusal(Optional<Emails.Code> before, Instant at, Settings now, boolean keepLive) {
        if (before.isEmpty()) {
            return null;
        }
        Emails.Code code = before.get();
        if (keepLive && code.expires().isAfter(at) && code.attemptsLeft() > 0) {
            return new Issued.Live(code.to());
        }
        Instant free = code.sent().plus(now.cooldown());
        return free.isAfter(at) ? new Issued.Cooldown(Duration.between(at, free)) : null;
    }

    private Issued sent(UUID account, Emails.Purpose purpose, EmailAddress to, Mailer.Outcome outcome, Settings now) {
        if (outcome == Mailer.Outcome.SENT) {
            return new Issued.Sent(to, now.codeTime());
        }
        emails.changeCode(account, purpose, before -> Optional.empty());
        return outcome == Mailer.Outcome.OFF ? new Issued.Off() : new Issued.Failed();
    }

    public boolean takes(UUID account, Emails.Purpose purpose, String typed) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(purpose, "purpose");
        Checked checked = reserved(
                account, purpose, Objects.requireNonNull(typed, "typed").strip());
        return checked instanceof Checked.Right;
    }

    public CompletableFuture<Checked> check(
            UUID account, Emails.Purpose purpose, String typed, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(purpose, "purpose");
        Objects.requireNonNull(typed, "typed");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        return lane.submit(() -> checked(account, purpose, typed.strip(), address, host));
    }

    private Checked checked(UUID account, Emails.Purpose purpose, String typed, String address, String host) {
        Checked checked = reserved(account, purpose, typed);
        if (!(checked instanceof Checked.Wrong wrong)) {
            return checked;
        }
        Optional<Duration> banned = failures.failed(address, host);
        if (banned.isPresent()) {
            return new Checked.Banned(banned.get());
        }
        return wrong.attemptsLeft() <= 0 ? new Checked.TooManyAttempts() : wrong;
    }

    private Checked reserved(UUID account, Emails.Purpose purpose, String typed) {
        Instant at = clock.get();
        AtomicReference<Emails.Code> found = new AtomicReference<>();
        emails.changeCode(account, purpose, before -> {
            found.set(before.orElse(null));
            if (before.isEmpty()
                    || !before.get().expires().isAfter(at)
                    || before.get().attemptsLeft() <= 0) {
                return Optional.empty();
            }
            return Optional.of(before.get().spent());
        });
        Emails.Code before = found.get();
        if (before == null) {
            return new Checked.NothingPending();
        }
        if (!before.expires().isAfter(at)) {
            return new Checked.Expired();
        }
        if (before.attemptsLeft() <= 0) {
            return new Checked.TooManyAttempts();
        }
        return matches(typed, before.hash()) ? taken(account, purpose, before) : wrong(account, purpose, before);
    }

    private Checked taken(UUID account, Emails.Purpose purpose, Emails.Code before) {
        AtomicBoolean took = new AtomicBoolean();
        emails.changeCode(account, purpose, now -> {
            boolean same = now.isPresent() && now.get().hash().equals(before.hash());
            took.set(same);
            return same ? Optional.empty() : now;
        });
        return took.get() ? new Checked.Right(before.to()) : new Checked.NothingPending();
    }

    private Checked wrong(UUID account, Emails.Purpose purpose, Emails.Code before) {
        int left = before.attemptsLeft() - 1;
        if (left <= 0) {
            emails.changeCode(
                    account, purpose, now -> now.filter(code -> !code.hash().equals(before.hash())));
        }
        return new Checked.Wrong(left);
    }

    private boolean matches(String typed, PasswordHash stored) {
        try (Password code = Password.of(typed)) {
            return !(hashing.verify(code, stored) instanceof Verification.Wrong);
        }
    }

    private PasswordHash hash(String code) {
        try (Password password = Password.of(code)) {
            return hashing.hash(password);
        }
    }

    private String digits(int length) {
        StringBuilder code = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            code.append((char) ('0' + random.nextInt(10)));
        }
        return code.toString();
    }
}
