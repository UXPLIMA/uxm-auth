package com.uxplima.auth.paper.adapter.outbound.network;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.logging.Logger;

import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.domain.network.NetworkSecret;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class NetworkMemberTest {

    private static final Optional<NetworkSecret> BEHIND_VELOCITY =
            NetworkSecret.fromForwarding("aB3dE5fG7hI9".getBytes(StandardCharsets.UTF_8));
    private static final String WRITTEN = "an-example-network-secret-of-enough-length";

    @TempDir
    Path folder;

    private NetworkMember member(String network, Optional<NetworkSecret> forwarded) throws IOException {
        Files.writeString(folder.resolve("config.conf"), "");
        Files.writeString(folder.resolve("network.conf"), "network { " + network + " }\n");
        PluginSettings settings = new PluginSettings(folder.resolve("config.conf"));
        return new NetworkMember(
                () -> settings.current().network(), forwarded, Logger.getLogger(NetworkMemberTest.class.getName()));
    }

    @Test
    void aServerBehindVelocityJoinsWithNothingWritten() throws IOException {
        NetworkMember member = member("enabled = auto", BEHIND_VELOCITY);
        member.start();

        assertThat(member.joined()).isTrue();
        assertThat(member.secret()).isEqualTo(BEHIND_VELOCITY);
        assertThat(member.claims()).isPresent();
        assertThat(member.state()).isEqualTo(NetworkMember.State.QUIET);
    }

    @Test
    void aServerThatStandsAloneStaysOut() throws IOException {
        NetworkMember member = member("enabled = auto", Optional.empty());
        member.start();

        assertThat(member.joined()).isFalse();
        assertThat(member.claims()).isEmpty();
        assertThat(member.state()).isEqualTo(NetworkMember.State.OFF);
    }

    @Test
    void aWrittenSecretJoinsAndWinsOverTheForwardingOne() throws IOException {
        NetworkMember member = member("enabled = auto, secret = \"" + WRITTEN + "\"", BEHIND_VELOCITY);

        assertThat(member.joined()).isTrue();
        assertThat(member.secret()).contains(new NetworkSecret(WRITTEN));
        assertThat(member.guessedTheSecret()).isFalse();
    }

    @Test
    void falseStaysOutAndTheDoctorHearsThatTheProxyPassesLoginsOn() throws IOException {
        NetworkMember member = member("enabled = false", BEHIND_VELOCITY);

        assertThat(member.joined()).isFalse();
        member.passedOver();
        assertThat(member.state()).isEqualTo(NetworkMember.State.IGNORED);
    }

    @Test
    void trueWithoutAnySecretRefusesToStart() throws IOException {
        NetworkMember member = member("enabled = true", Optional.empty());

        assertThatThrownBy(member::start).hasMessageContaining("network.secret is empty");
        assertThat(member.claims()).isEmpty();
        assertThat(member.state()).isEqualTo(NetworkMember.State.NO_SECRET);
    }

    @Test
    void theNameIsTheWrittenOneOrTheOneTheProxyUses() throws IOException {
        NetworkMember named = member("server-name = lobby", BEHIND_VELOCITY);
        named.took("survival");
        assertThat(named.name()).isEqualTo("lobby");

        NetworkMember nameless = member("enabled = auto", BEHIND_VELOCITY);
        assertThat(nameless.name()).isEmpty();
        nameless.took("survival");
        assertThat(nameless.name()).isEqualTo("survival");
        assertThat(nameless.state()).isEqualTo(NetworkMember.State.ON);
    }
}
