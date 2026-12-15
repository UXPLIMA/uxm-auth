package com.uxplima.auth.velocity.bootstrap;

import org.jspecify.annotations.Nullable;

final class NoWaitingWorld extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    NoWaitingWorld(String message, @Nullable Throwable cause) {
        super(message, cause);
    }
}
