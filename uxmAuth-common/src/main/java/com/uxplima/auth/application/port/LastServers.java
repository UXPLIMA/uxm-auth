package com.uxplima.auth.application.port;

import java.util.Optional;
import java.util.UUID;

public interface LastServers {

    Optional<String> of(UUID accountId);

    void remember(UUID accountId, String server);
}
