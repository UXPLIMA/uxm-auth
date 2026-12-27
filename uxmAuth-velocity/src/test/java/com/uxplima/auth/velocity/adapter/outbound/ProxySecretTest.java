package com.uxplima.auth.velocity.adapter.outbound;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import com.uxplima.auth.domain.network.NetworkSecret;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProxySecretTest {

    private static final Optional<NetworkSecret> FORWARDED =
            NetworkSecret.fromForwarding("aB3dE5fG7hI9".getBytes(StandardCharsets.UTF_8));
    private static final String WRITTEN = "an-example-network-secret-of-enough-length";

    @TempDir
    Path folder;

    @Test
    void aNewProxyTakesTheForwardingSecretAndWritesNoFile() {
        ProxySecret.Loaded loaded = ProxySecret.loadOrCreate(folder, "", FORWARDED);

        assertThat(loaded.origin()).isEqualTo(ProxySecret.Origin.FORWARDING);
        assertThat(Optional.of(loaded.secret())).isEqualTo(FORWARDED);
        assertThat(folder.resolve(ProxySecret.FILE)).doesNotExist();
    }

    @Test
    void aProxyThatMadeItsSecretBeforeKeepsIt() throws IOException {
        Files.writeString(folder.resolve(ProxySecret.FILE), WRITTEN + "\n");

        ProxySecret.Loaded loaded = ProxySecret.loadOrCreate(folder, "", FORWARDED);

        assertThat(loaded.origin()).isEqualTo(ProxySecret.Origin.FILE);
        assertThat(loaded.secret()).isEqualTo(new NetworkSecret(WRITTEN));
    }

    @Test
    void aWrittenSecretWinsOverEverything() {
        ProxySecret.Loaded loaded = ProxySecret.loadOrCreate(folder, WRITTEN, FORWARDED);

        assertThat(loaded.origin()).isEqualTo(ProxySecret.Origin.WRITTEN);
        assertThat(loaded.secret()).isEqualTo(new NetworkSecret(WRITTEN));
    }

    @Test
    void withoutModernForwardingTheProxyMakesOne() {
        ProxySecret.Loaded loaded = ProxySecret.loadOrCreate(folder, "", Optional.empty());

        assertThat(loaded.origin()).isEqualTo(ProxySecret.Origin.CREATED);
        assertThat(folder.resolve(ProxySecret.FILE)).exists();
    }
}
