package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface RememberedSessions {

    void remember(UUID account, String address, String host, Instant until);

    boolean holds(UUID account, String address, String host, Instant now);

    void forget(UUID account);

    Optional<Boolean> choice(UUID account);

    void choose(UUID account, boolean remember);
}
