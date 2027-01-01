package com.uxplima.auth.velocity.adapter.outbound.event;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.Consumer;
import java.util.function.Function;

import com.uxplima.auth.api.velocity.event.VouchEvent;
import com.uxplima.auth.velocity.adapter.Stub;
import com.velocitypowered.api.proxy.Player;
import org.junit.jupiter.api.Test;

class VelocityEventsTest {

    private static final UUID STEVE = UUID.randomUUID();

    private final Player player = Stub.of(Player.class, (method, args) -> {
        throw new UnsupportedOperationException(method);
    });

    @Test
    void aListenerVouchesForThePlayerUnderTheNameOfTheAccount() {
        VelocityEvents events = heardBy(event -> {
            assertThat(event.player()).isSameAs(player);
            assertThat(event.account()).isEqualTo(STEVE);
            assertThat(event.name()).isEqualTo("Steve_");
            event.vouch();
        });

        assertThat(events.vouched(player, STEVE, "Steve_")).isTrue();
    }

    @Test
    void nobodyIsVouchedForWhenNoListenerSaysSo() {
        assertThat(heardBy(event -> {}).vouched(player, STEVE, "Steve")).isFalse();
    }

    @Test
    void aVouchIsWaitedFor() {
        VelocityEvents events = asking(event -> CompletableFuture.runAsync(event::vouch));

        assertThat(events.vouched(player, STEVE, "Steve")).isTrue();
    }

    @Test
    void aBusThatFailsIsNotAnAnswer() {
        VelocityEvents events = asking(event -> {
            event.vouch();
            return CompletableFuture.failedFuture(new IllegalStateException("the proxy is closing"));
        });

        assertThatThrownBy(() -> events.vouched(player, STEVE, "Steve")).isInstanceOf(CompletionException.class);
    }

    private static VelocityEvents heardBy(Consumer<VouchEvent> listener) {
        return asking(event -> {
            listener.accept(event);
            return CompletableFuture.completedFuture(event);
        });
    }

    private static VelocityEvents asking(Function<VouchEvent, CompletableFuture<?>> bus) {
        return new VelocityEvents(id -> Optional.empty(), new VelocityEvents.Bus() {
            @Override
            public CompletableFuture<?> ask(Object event) {
                return bus.apply((VouchEvent) event);
            }

            @Override
            public void tell(Object event) {
                throw new UnsupportedOperationException(event.toString());
            }
        });
    }
}
