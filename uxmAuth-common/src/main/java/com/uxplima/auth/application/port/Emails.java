package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.UnaryOperator;

import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.mail.EmailAddress;

public interface Emails {

    enum Purpose {
        VERIFY,
        LOGIN,
        RECOVERY
    }

    record Code(EmailAddress to, PasswordHash hash, Instant expires, int attemptsLeft, Instant sent) {
        public Code {
            Objects.requireNonNull(to, "to");
            Objects.requireNonNull(hash, "hash");
            Objects.requireNonNull(expires, "expires");
            Objects.requireNonNull(sent, "sent");
        }

        public Code spent() {
            return new Code(to, hash, expires, attemptsLeft - 1, sent);
        }
    }

    Optional<EmailAddress> address(UUID account);

    void setAddress(UUID account, EmailAddress address);

    void removeAddress(UUID account);

    boolean mailsLoginCode(UUID account);

    void setMailsLoginCode(UUID account, boolean on);

    Optional<Code> code(UUID account, Purpose purpose);

    Optional<Code> changeCode(UUID account, Purpose purpose, UnaryOperator<Optional<Code>> change);
}
