package com.uxplima.auth.application.port;

import java.util.Optional;

import com.uxplima.auth.domain.premium.UuidScheme;

public interface SchemeRecord {

    Optional<UuidScheme> recorded();

    void replace(UuidScheme scheme);
}
