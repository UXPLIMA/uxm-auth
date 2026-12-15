package com.uxplima.auth.adapter.outbound.geo;

import java.io.Closeable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import com.uxplima.auth.application.port.Countries;
import org.jspecify.annotations.Nullable;

public final class CountryBook implements Countries, Closeable {

    private static final int TRIES = 8;

    private final Path folder;
    private final AtomicReference<@Nullable CountryFile> open = new AtomicReference<>();

    public CountryBook(Path folder) {
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    public void reload() throws IOException {
        Path file = folder.resolve(CountryFile.NAME);
        CountryFile now = Files.isRegularFile(file) ? CountryFile.read(file) : null;
        CountryFile before = open.getAndSet(now);
        if (before != null) {
            before.close();
        }
    }

    @Override
    public boolean ready() {
        return open.get() != null;
    }

    @Override
    public Optional<String> of(String address) {
        Objects.requireNonNull(address, "address");
        CountryFile file = open.get();
        for (int tried = 0; file != null && tried < TRIES; tried++) {
            try {
                return file.of(address);
            } catch (CountryFile.Closed swapped) {
                file = open.get();
            }
        }
        return Optional.empty();
    }

    @Override
    public void close() throws IOException {
        CountryFile before = open.getAndSet(null);
        if (before != null) {
            before.close();
        }
    }
}
