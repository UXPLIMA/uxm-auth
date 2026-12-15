package com.uxplima.auth.application.port;

import java.util.Optional;

public interface Countries {

    boolean ready();

    Optional<String> of(String address);
}
