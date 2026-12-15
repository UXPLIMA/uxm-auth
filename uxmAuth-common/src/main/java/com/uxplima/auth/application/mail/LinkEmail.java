package com.uxplima.auth.application.mail;

import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.application.port.Mailer;
import com.uxplima.auth.domain.mail.DomainRule;
import com.uxplima.auth.domain.mail.EmailAddress;
import com.uxplima.auth.domain.name.PlayerName;

public final class LinkEmail {

    public sealed interface Outcome {
        record Sent(String masked, Duration lasts) implements Outcome {}

        record NotAnAddress() implements Outcome {}

        record DomainRefused() implements Outcome {}

        record AlreadyLinked(String masked) implements Outcome {}

        record Cooldown(Duration left) implements Outcome {}

        record MailOff() implements Outcome {}

        record MailFailed() implements Outcome {}

        record Confirmed(String masked) implements Outcome {}

        record Wrong(int attemptsLeft) implements Outcome {}

        record Expired() implements Outcome {}

        record NothingPending() implements Outcome {}

        record TooManyAttempts() implements Outcome {}

        record Banned(Duration lasts) implements Outcome {}

        record Removed(String masked) implements Outcome {}

        record NoneLinked() implements Outcome {}

        record FactorOn() implements Outcome {}

        record Required() implements Outcome {}
    }

    private final Emails emails;
    private final MailCodes codes;
    private final Supplier<DomainRule> domains;
    private final HashingLane lane;
    private final BooleanSupplier required;

    public LinkEmail(Emails emails, MailCodes codes, Supplier<DomainRule> domains, HashingLane lane) {
        this(emails, codes, domains, lane, () -> false);
    }

    public LinkEmail(
            Emails emails, MailCodes codes, Supplier<DomainRule> domains, HashingLane lane, BooleanSupplier required) {
        this.emails = Objects.requireNonNull(emails, "emails");
        this.codes = Objects.requireNonNull(codes, "codes");
        this.domains = Objects.requireNonNull(domains, "domains");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.required = Objects.requireNonNull(required, "required");
    }

    public Optional<EmailAddress> linked(UUID account) {
        return emails.address(Objects.requireNonNull(account, "account"));
    }

    public CompletableFuture<Outcome> add(UUID account, PlayerName name, String typed, Locale language) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(language, "language");
        Optional<EmailAddress> parsed = EmailAddress.parse(Objects.requireNonNull(typed, "typed"));
        if (parsed.isEmpty()) {
            return done(new Outcome.NotAnAddress());
        }
        EmailAddress to = parsed.get();
        if (!domains.get().takes(to)) {
            return done(new Outcome.DomainRefused());
        }
        return lane.submit(() -> blocked(account, to)).thenCompose(blocked -> {
            if (blocked.isPresent()) {
                return done(blocked.get());
            }
            return codes.issue(
                            account,
                            Emails.Purpose.VERIFY,
                            to,
                            Mailer.Kind.VERIFY,
                            language,
                            Map.of("player", name.value()))
                    .thenApply(LinkEmail::issued);
        });
    }

    private Optional<Outcome> blocked(UUID account, EmailAddress to) {
        if (emails.mailsLoginCode(account)) {
            return Optional.of(new Outcome.FactorOn());
        }
        return linked(account).filter(to::equals).map(same -> new Outcome.AlreadyLinked(same.masked()));
    }

    private static Outcome issued(MailCodes.Issued issued) {
        return switch (issued) {
            case MailCodes.Issued.Sent sent -> new Outcome.Sent(sent.to().masked(), sent.lasts());
            case MailCodes.Issued.Cooldown cooldown -> new Outcome.Cooldown(cooldown.left());
            case MailCodes.Issued.Live live -> throw new IllegalStateException("a link always sends a fresh code");
            case MailCodes.Issued.Off off -> new Outcome.MailOff();
            case MailCodes.Issued.Failed failed -> new Outcome.MailFailed();
        };
    }

    public CompletableFuture<Outcome> confirm(UUID account, String code, String address, String host) {
        Objects.requireNonNull(account, "account");
        return codes.check(account, Emails.Purpose.VERIFY, code, address, host)
                .thenApply(checked -> confirmed(account, checked));
    }

    private Outcome confirmed(UUID account, MailCodes.Checked checked) {
        return switch (checked) {
            case MailCodes.Checked.Right right -> {
                emails.setAddress(account, right.to());
                yield new Outcome.Confirmed(right.to().masked());
            }
            case MailCodes.Checked.Wrong wrong -> new Outcome.Wrong(wrong.attemptsLeft());
            case MailCodes.Checked.Expired expired -> new Outcome.Expired();
            case MailCodes.Checked.NothingPending nothing -> new Outcome.NothingPending();
            case MailCodes.Checked.TooManyAttempts tooMany -> new Outcome.TooManyAttempts();
            case MailCodes.Checked.Banned banned -> new Outcome.Banned(banned.lasts());
        };
    }

    public CompletableFuture<Outcome> remove(UUID account) {
        Objects.requireNonNull(account, "account");
        return lane.submit(() -> {
            Optional<EmailAddress> linked = linked(account);
            if (linked.isEmpty()) {
                return new Outcome.NoneLinked();
            }
            if (emails.mailsLoginCode(account)) {
                return new Outcome.FactorOn();
            }
            if (required.getAsBoolean()) {
                return new Outcome.Required();
            }
            emails.removeAddress(account);
            return new Outcome.Removed(linked.get().masked());
        });
    }

    private static CompletableFuture<Outcome> done(Outcome outcome) {
        return CompletableFuture.completedFuture(outcome);
    }
}
