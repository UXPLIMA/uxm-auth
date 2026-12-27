package com.uxplima.auth.velocity.adapter.outbound;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.domain.network.NetworkSecret;

public final class ProxySecret {

    public static final String FILE = "network-secret.txt";

    public enum Origin {
        WRITTEN,
        FILE,
        FORWARDING,
        CREATED
    }

    public record Loaded(NetworkSecret secret, Path file, Origin origin) {
        public Loaded {
            Objects.requireNonNull(secret, "secret");
            Objects.requireNonNull(file, "file");
            Objects.requireNonNull(origin, "origin");
        }
    }

    private ProxySecret() {}

    private static void writePrivately(Path file, String text) throws IOException {
        if (file.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.createFile(file, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        } else {
            Files.createFile(file);
        }
        Files.writeString(file, text, StandardCharsets.UTF_8);
    }

    public static Loaded loadOrCreate(Path folder, String configured, Optional<NetworkSecret> forwarded) {
        Objects.requireNonNull(forwarded, "forwarded");
        Objects.requireNonNull(folder, "folder");
        Objects.requireNonNull(configured, "configured");
        Path file = folder.resolve(FILE);
        if (!configured.isBlank()) {
            return new Loaded(NetworkSecret.parse(configured), file, Origin.WRITTEN);
        }
        try {
            if (Files.isRegularFile(file)) {
                return new Loaded(
                        NetworkSecret.parse(Files.readString(file, StandardCharsets.UTF_8)), file, Origin.FILE);
            }
            if (forwarded.isPresent()) {
                return new Loaded(forwarded.get(), file, Origin.FORWARDING);
            }
            NetworkSecret made = NetworkSecret.generate();
            Files.createDirectories(folder);
            writePrivately(file, made.encoded() + System.lineSeparator());
            return new Loaded(made, file, Origin.CREATED);
        } catch (IOException unreadable) {
            throw new UncheckedIOException("Cannot read or write the network secret at " + file, unreadable);
        }
    }
}
