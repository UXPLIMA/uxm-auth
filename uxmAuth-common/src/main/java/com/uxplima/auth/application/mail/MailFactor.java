package com.uxplima.auth.application.mail;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.factor.FactorCheck;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.domain.mail.EmailAddress;

public final class MailFactor {

    public sealed interface Outcome {
        record On(String masked) implements Outcome {}

        record Off() implements Outcome {}

        record AlreadyOn() implements Outcome {}

        record NotOn() implements Outcome {}

        record NoAddress() implements Outcome {}

        record Wrong() implements Outcome {}

        record Banned(Duration lasts) implements Outcome {}
    }

    @FunctionalInterface
    public interface Proof {
        boolean passes(UUID account, String typed);
    }

    private final Emails emails;
    private final Proof proof;
    private final LogIn.Failures failures;

    public MailFactor(Emails emails, Proof proof, LogIn.Failures failures) {
        this.emails = Objects.requireNonNull(emails, "emails");
        this.proof = Objects.requireNonNull(proof, "proof");
        this.failures = Objects.requireNonNull(failures, "failures");
    }

    public static Proof by(FactorCheck check, Supplier<Instant> clock) {
        Objects.requireNonNull(check, "check");
        Objects.requireNonNull(clock, "clock");
        return (account, typed) -> check.passes(account, typed, clock.get());
    }

    public Outcome on(UUID account) {
        Objects.requireNonNull(account, "account");
        Optional<EmailAddress> linked = emails.address(account);
        if (linked.isEmpty()) {
            return new Outcome.NoAddress();
        }
        if (emails.mailsLoginCode(account)) {
            return new Outcome.AlreadyOn();
        }
        emails.setMailsLoginCode(account, true);
        return new Outcome.On(linked.get().masked());
    }

    public Outcome off(UUID account, String typed, String address, String host) {
        Objects.requireNonNull(account, "account");
        Objects.requireNonNull(typed, "typed");
        Objects.requireNonNull(address, "address");
        Objects.requireNonNull(host, "host");
        if (!emails.mailsLoginCode(account)) {
            return new Outcome.NotOn();
        }
        if (!proof.passes(account, typed)) {
            return failures.failed(address, host)
                    .<Outcome>map(Outcome.Banned::new)
                    .orElseGet(Outcome.Wrong::new);
        }
        emails.setMailsLoginCode(account, false);
        emails.changeCode(account, Emails.Purpose.LOGIN, before -> Optional.empty());
        return new Outcome.Off();
    }
}
