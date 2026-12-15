package com.uxplima.auth.application.port;

import com.uxplima.auth.domain.password.Password;

@FunctionalInterface
public interface BreachedPasswords {

    BreachedPasswords NONE = password -> false;

    boolean breached(Password password);
}
