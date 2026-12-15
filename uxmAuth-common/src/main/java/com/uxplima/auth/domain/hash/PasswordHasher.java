package com.uxplima.auth.domain.hash;

import com.uxplima.auth.domain.password.Password;

public interface PasswordHasher {

    HashAlgorithm algorithm();

    PasswordHash hash(Password password);

    boolean verify(Password password, PasswordHash hash);

    boolean isCurrent(PasswordHash hash);
}
