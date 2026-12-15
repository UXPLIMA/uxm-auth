package com.uxplima.auth.application.port;

import java.util.stream.Stream;

public interface ImportSource extends AutoCloseable {

    String key();

    Stream<ImportedAccount> read();

    @Override
    void close();
}
