package com.uxplima.auth.adapter.outbound;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record Library(String group, String name, String version, String sha256) {

    public static final String SQLITE = "sqlite-jdbc";
    public static final String MARIADB = "mariadb-java-client";
    public static final String POSTGRESQL = "postgresql";
    public static final String H2 = "h2";
    public static final String BOUNCY_CASTLE = "bcprov-jdk18on";

    public static final Set<String> REDIS = Set.of(
            "lettuce-core",
            "netty-codec-dns",
            "netty-resolver-dns",
            "reactor-core",
            "reactive-streams",
            "redis-authx-core");

    private static final String LIST = "uxmauth-libraries.txt";

    public Library {
        Objects.requireNonNull(group, "group");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(version, "version");
        Objects.requireNonNull(sha256, "sha256");
    }

    public static List<Library> all() {
        try (InputStream list = Library.class.getClassLoader().getResourceAsStream(LIST)) {
            if (list == null) {
                throw new IllegalStateException(LIST + " is not in this jar.");
            }
            return new String(list.readAllBytes(), StandardCharsets.UTF_8)
                    .lines()
                    .map(Library::parse)
                    .toList();
        } catch (IOException unreadable) {
            throw new UncheckedIOException(unreadable);
        }
    }

    public String coordinates() {
        return group + ":" + name + ":" + version;
    }

    public String file() {
        return name + "-" + version + ".jar";
    }

    public String path() {
        return group.replace('.', '/') + "/" + name + "/" + version + "/" + file();
    }

    private static Library parse(String line) {
        List<String> parts = List.of(line.split("[: ]", -1));
        if (parts.size() != 4) {
            throw new IllegalStateException(LIST + " has a line that is not a library: " + line);
        }
        return new Library(parts.get(0), parts.get(1), parts.get(2), parts.get(3));
    }
}
