package com.uxplima.auth.application.port;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface ImportMarks {

    Optional<Instant> completed(String key);

    void complete(String key, Instant at);

    boolean wrote(String key, UUID account);

    void written(String key, UUID account);
}
