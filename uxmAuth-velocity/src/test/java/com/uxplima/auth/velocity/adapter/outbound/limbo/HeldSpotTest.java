package com.uxplima.auth.velocity.adapter.outbound.limbo;

import static org.assertj.core.api.Assertions.assertThat;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import org.junit.jupiter.api.Test;

class HeldSpotTest {

    private final HeldSpot held = new HeldSpot(new AuthSettings.Spot(0.5, 100, 0.5, 0, 0));

    @Test
    void aStepAJumpOrAFallLeavesTheSpot() {
        assertThat(held.isLeftBy(0.7, 100, 0.5)).isTrue();
        assertThat(held.isLeftBy(0.5, 100.42, 0.5)).isTrue();
        assertThat(held.isLeftBy(0.5, 99.5, 0.5)).isTrue();
        assertThat(held.isLeftBy(0.5, 100, 0.3)).isTrue();
    }

    @Test
    void aPlayerWhoStandsStillIsLeftAlone() {
        assertThat(held.isLeftBy(0.5, 100, 0.5)).isFalse();
        assertThat(held.isLeftBy(0.5, 100.001, 0.499)).isFalse();
    }

    @Test
    void beingPutBackKeepsWhereThePlayerLooks() {
        held.look(90, -20);

        assertThat(held.spot()).isEqualTo(new AuthSettings.Spot(0.5, 100, 0.5, 90, -20));
    }
}
