package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.name.PlayerName;
import org.jspecify.annotations.Nullable;

public interface Disputes {

    void raise(PlayerName name, UUID premiumId, Instant at);

    Optional<Dispute> of(PlayerName name);

    void resolve(PlayerName name);

    void keep(PlayerName name, UUID holder);

    record Dispute(
            UUID premiumId, Instant raisedAt, @Nullable UUID keptFor) {
        public Dispute {
            Objects.requireNonNull(premiumId, "premiumId");
            Objects.requireNonNull(raisedAt, "raisedAt");
        }

        public Dispute(UUID premiumId, Instant raisedAt) {
            this(premiumId, raisedAt, null);
        }

        public boolean kept() {
            return keptFor != null;
        }
    }
}
