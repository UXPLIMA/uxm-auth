package com.uxplima.auth.adapter.outbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.uxplima.uxmlib.storage.sql.StorageDrivers;
import org.junit.jupiter.api.Test;

class LibraryTest {

    @Test
    void theListHoldsEveryLibraryAStartCanAskFor() {
        Set<String> asked = new HashSet<>(Library.REDIS);
        asked.addAll(List.of(Library.SQLITE, Library.MARIADB, Library.POSTGRESQL, Library.H2, Library.BOUNCY_CASTLE));

        assertThat(Library.all()).extracting(Library::name).containsExactlyInAnyOrderElementsOf(asked);
        assertThat(Library.all())
                .allSatisfy(library -> assertThat(library.sha256()).matches("[0-9a-f]{64}"));
    }

    @Test
    void theDriversAreTheVersionsUxmLibIsBuiltFor() {
        assertThat(Library.all()).extracting(Library::coordinates).containsAll(StorageDrivers.coordinates());
    }

    @Test
    void aLibraryIsFoundWhereMavenKeepsIt() {
        assertThat(new Library("org.example.a", "hello", "1.0", "").path())
                .isEqualTo("org/example/a/hello/1.0/hello-1.0.jar");
    }

    @Test
    void everyDatabaseHasItsDriver() {
        assertThat(List.of("sqlite", "mysql", "mariadb", "postgresql", "h2"))
                .extracting(scheme -> AuthDatabase.libraryOf("jdbc:" + scheme + "://host/db", "storage.jdbc-url"))
                .containsExactly(Library.SQLITE, Library.MARIADB, Library.MARIADB, Library.POSTGRESQL, Library.H2);
    }
}
