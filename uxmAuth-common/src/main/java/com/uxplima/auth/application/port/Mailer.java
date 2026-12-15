package com.uxplima.auth.application.port;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import com.uxplima.auth.domain.mail.EmailAddress;

public interface Mailer {

    enum Kind {
        VERIFY("verify"),
        LOGIN_CODE("login-code"),
        RECOVERY("recovery");

        private final String file;

        Kind(String file) {
            this.file = file;
        }

        public String file() {
            return file;
        }
    }

    enum Outcome {
        SENT,
        OFF,
        FAILED
    }

    Mailer NONE = (kind, to, language, values) -> {
        Objects.requireNonNull(kind, "kind");
        return CompletableFuture.completedFuture(Outcome.OFF);
    };

    CompletableFuture<Outcome> send(Kind kind, EmailAddress to, Locale language, Map<String, String> values);
}
