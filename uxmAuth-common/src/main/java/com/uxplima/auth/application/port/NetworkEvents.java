package com.uxplima.auth.application.port;

import java.util.function.Consumer;

import com.uxplima.auth.domain.network.Bulletin;

public interface NetworkEvents extends AutoCloseable {

    void publish(Bulletin bulletin);

    void listen(Consumer<Bulletin> listener);

    @Override
    default void close() {}
}
