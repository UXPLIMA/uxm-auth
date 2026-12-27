package com.uxplima.auth.domain.network;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;

class NetworkSecretTest {

    private static byte[] bytes(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    @Test
    void bothSidesMakeTheSameSecretFromTheSameForwardingSecret() {
        assertThat(NetworkSecret.fromForwarding(bytes("aB3dE5fG7hI9")))
                .isPresent()
                .isEqualTo(NetworkSecret.fromForwarding(bytes("aB3dE5fG7hI9")))
                .isNotEqualTo(NetworkSecret.fromForwarding(bytes("aB3dE5fG7hI8")));
    }

    @Test
    void theForwardingSecretItselfIsNotTheNetworkSecret() {
        String forwarding = "a-forwarding-secret-that-is-long-enough-already";

        assertThat(NetworkSecret.fromForwarding(bytes(forwarding)).orElseThrow().encoded())
                .doesNotContain(forwarding);
    }

    @Test
    void aShortOrEmptyForwardingSecretMakesNone() {
        assertThat(NetworkSecret.fromForwarding(bytes(""))).isEmpty();
        assertThat(NetworkSecret.fromForwarding(bytes("elevenchars"))).isEmpty();
    }

    @Test
    void joiningReadsTheOldWordsAndTheNewOne() {
        assertThat(Joining.parse("auto")).isEqualTo(Joining.AUTO);
        assertThat(Joining.parse("true")).isEqualTo(Joining.ALWAYS);
        assertThat(Joining.parse("false")).isEqualTo(Joining.NEVER);
        assertThatThrownBy(() -> Joining.parse("maybe")).hasMessageContaining("auto, true, false");
    }
}
