package com.uxplima.auth.velocity.adapter.outbound;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

import com.uxplima.auth.adapter.outbound.Library;
import org.slf4j.Logger;

public final class LibraryFolder {

    public interface Source {

        InputStream open(URI address) throws IOException;
    }

    public static final List<URI> REPOSITORIES = List.of(
            URI.create("https://maven-central.storage-download.googleapis.com/maven2/"),
            URI.create("https://repo1.maven.org/maven2/"));

    private static final Duration CONNECT = Duration.ofSeconds(10);
    private static final Duration ANSWER = Duration.ofSeconds(60);

    private final Path folder;
    private final Source source;
    private final Logger logger;

    public LibraryFolder(Path folder, Source source, Logger logger) {
        this.folder = Objects.requireNonNull(folder, "folder");
        this.source = Objects.requireNonNull(source, "source");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    public static Source web() {
        return address -> {
            try (HttpClient client = HttpClient.newBuilder()
                    .connectTimeout(CONNECT)
                    .followRedirects(HttpClient.Redirect.NORMAL)
                    .build()) {
                HttpResponse<byte[]> answer = client.send(
                        HttpRequest.newBuilder(address).timeout(ANSWER).build(),
                        HttpResponse.BodyHandlers.ofByteArray());
                if (answer.statusCode() != 200) {
                    throw new IOException("the answer was " + answer.statusCode());
                }
                return new ByteArrayInputStream(answer.body());
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
                throw new IOException("the download was interrupted", stopped);
            }
        };
    }

    public Path fetch(Library library) {
        Objects.requireNonNull(library, "library");
        Path jar = folder.resolve(library.file());
        try {
            if (Files.isRegularFile(jar) && sha256(Files.readAllBytes(jar)).equals(library.sha256())) {
                return jar;
            }
            Files.createDirectories(folder);
        } catch (IOException unreadable) {
            throw new IllegalStateException("Could not read " + jar + ": " + unreadable.getMessage(), unreadable);
        }
        logger.info("Downloading {}.", library.file());
        IllegalStateException failed = new IllegalStateException("Could not download " + library.file()
                + " from Maven Central. Let the proxy reach the internet, or put the file in " + folder + " yourself.");
        for (URI repository : REPOSITORIES) {
            try {
                save(library, repository, jar);
                return jar;
            } catch (IOException missed) {
                failed.addSuppressed(missed);
            }
        }
        throw failed;
    }

    private void save(Library library, URI repository, Path jar) throws IOException {
        byte[] bytes;
        try (InputStream in = source.open(repository.resolve(library.path()))) {
            bytes = in.readAllBytes();
        }
        if (!sha256(bytes).equals(library.sha256())) {
            throw new IOException(repository.getHost() + " sent a file that is not the expected " + library.file());
        }
        Path part = Files.createTempFile(folder, library.name(), ".part");
        try {
            Files.write(part, bytes);
            Files.move(part, jar, StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(part);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (GeneralSecurityException missing) {
            throw new IllegalStateException("This Java has no SHA-256, which every Java must have", missing);
        }
    }
}
