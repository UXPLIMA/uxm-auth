package com.uxplima.auth.paper.bootstrap;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.logging.Logger;

import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.domain.network.NetworkSecret;
import com.uxplima.auth.paper.adapter.outbound.network.NetworkMember;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class FactorSealTest {

    private static final Optional<NetworkSecret> FORWARDED =
            NetworkSecret.fromForwarding("aB3dE5fG7hI9".getBytes(StandardCharsets.UTF_8));
    private static final String WRITTEN = "secret = \"an-example-network-secret-of-enough-length\"";

    @TempDir
    Path folder;

    private NetworkMember member(String network) throws IOException {
        Files.createDirectories(folder.resolve("data"));
        Files.writeString(folder.resolve("config.conf"), "");
        Files.writeString(folder.resolve("network.conf"), "network { " + network + " }\n");
        PluginSettings settings = new PluginSettings(folder.resolve("config.conf"));
        return new NetworkMember(
                () -> settings.current().network(), FORWARDED, Logger.getLogger(FactorSealTest.class.getName()));
    }

    @Test
    void aTwoFactorSecretStillOpensAfterANetworkSecretIsWritten() throws IOException {
        byte[] secret = {1, 2, 3};
        String sealed = FactorGraph.seal(member("enabled = auto"), folder).seal(secret);

        assertThat(FactorGraph.seal(member(WRITTEN), folder).open(sealed)).isEqualTo(secret);
    }

    @Test
    void aTwoFactorSecretOfALoneServerStillOpensAfterItJoins() throws IOException {
        byte[] secret = {4, 5, 6};
        String sealed = FactorGraph.seal(member("enabled = false"), folder).seal(secret);

        assertThat(FactorGraph.seal(member("enabled = auto"), folder).open(sealed))
                .isEqualTo(secret);
    }
}
