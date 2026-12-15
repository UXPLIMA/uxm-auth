package com.uxplima.auth.application.port;

import java.util.Map;

public interface DatabaseCopy extends AutoCloseable {

    Map<String, Long> sourceRows();

    Map<String, Long> targetRows();

    Map<String, Long> copy();

    @Override
    void close();
}
