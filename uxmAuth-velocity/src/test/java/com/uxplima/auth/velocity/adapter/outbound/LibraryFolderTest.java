package com.uxplima.auth.velocity.adapter.outbound;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.uxplima.auth.adapter.outbound.Library;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

class LibraryFolderTest {

    private static final Library HELLO = new Library(
            "org.example", "hello", "1.0", "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824");

    @TempDir
    Path folder;

    private final List<URI> asked = new ArrayList<>();

    private LibraryFolder answering(String first, String second) {
        return new LibraryFolder(
                folder.resolve("libraries"),
                address -> {
                    asked.add(address);
                    String body = asked.size() == 1 ? first : second;
                    if (body.isEmpty()) {
                        throw new IOException("no answer");
                    }
                    return new ByteArrayInputStream(body.getBytes(StandardCharsets.UTF_8));
                },
                NOPLogger.NOP_LOGGER);
    }

    @Test
    void aLibraryIsDownloadedOnceAndThenReadFromTheFolder() throws IOException {
        LibraryFolder libraries = answering("hello", "");

        Path jar = libraries.fetch(HELLO);

        assertThat(libraries.fetch(HELLO)).isEqualTo(jar);
        assertThat(Files.readString(jar)).isEqualTo("hello");
        assertThat(asked)
                .containsExactly(LibraryFolder.REPOSITORIES.get(0).resolve("org/example/hello/1.0/hello-1.0.jar"));
    }

    @Test
    void theSecondRepositoryIsAskedWhenTheFirstSendsAnotherFile() throws IOException {
        Path jar = answering("tampered", "hello").fetch(HELLO);

        assertThat(Files.readString(jar)).isEqualTo("hello");
        assertThat(asked).hasSize(2);
    }

    @Test
    void aFileThatIsNotTheExpectedOneIsNeverKept() throws IOException {
        LibraryFolder libraries = answering("tampered", "tampered");

        assertThatThrownBy(() -> libraries.fetch(HELLO))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("hello-1.0.jar");
        try (var left = Files.list(folder.resolve("libraries"))) {
            assertThat(left).isEmpty();
        }
    }

    @Test
    void aDamagedFileInTheFolderIsDownloadedAgain() throws IOException {
        Files.createDirectories(folder.resolve("libraries"));
        Files.writeString(folder.resolve("libraries/hello-1.0.jar"), "half");

        assertThat(Files.readString(answering("hello", "").fetch(HELLO))).isEqualTo("hello");
    }
}
