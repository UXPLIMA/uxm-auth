package com.uxplima.auth.application.port;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.factor.TotpSecret;
import com.uxplima.auth.domain.hash.PasswordHash;

public interface Factors {

    record App(TotpSecret secret, long lastStep) {
        public App {
            Objects.requireNonNull(secret, "secret");
        }
    }

    Optional<App> app(UUID account);

    void setApp(UUID account, TotpSecret secret);

    void removeApp(UUID account);

    boolean useStep(UUID account, long step);

    List<PasswordHash> backupCodes(UUID account);

    void setBackupCodes(UUID account, List<PasswordHash> codes);

    boolean useBackupCode(UUID account, PasswordHash code);
}
