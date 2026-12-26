package com.uxplima.auth.paper.adapter.outbound.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.UUID;

import org.junit.jupiter.api.Test;

class ProxyClientsTest {

    private final ProxyClients clients = new ProxyClients();
    private final UUID id = UUID.randomUUID();

    @Test
    void aClientTheProxySaidNothingOfReadsDialogs() {
        assertThat(clients.test(id)).isTrue();
    }

    @Test
    void theLastClaimDecides() {
        clients.told(id, false);
        assertThat(clients.test(id)).isFalse();

        clients.told(id, true);
        assertThat(clients.test(id)).isTrue();
    }

    @Test
    void theOldestIsForgottenOnceThereAreTooMany() {
        clients.told(id, false);
        for (int i = 0; i < ProxyClients.MOST; i++) {
            clients.told(UUID.randomUUID(), false);
        }

        assertThat(clients.test(id)).isTrue();
    }
}
