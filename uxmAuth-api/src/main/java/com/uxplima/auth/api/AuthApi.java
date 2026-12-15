package com.uxplima.auth.api;

import java.util.Optional;
import java.util.UUID;

public interface AuthApi {

    boolean isAuthenticated(UUID player);

    Optional<LoginWay> method(UUID player);

    Optional<AccountType> kind(UUID player);
}
