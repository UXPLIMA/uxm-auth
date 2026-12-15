package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.concurrent.CompletableFuture;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import org.jspecify.annotations.Nullable;

public interface FactorOffer {

    FactorOffer NONE = new FactorOffer() {
        @Override
        public void offer(Audience reader, @Nullable Component reason) {}

        @Override
        public CompletableFuture<Void> answer(Guest guest, String code) {
            return CompletableFuture.completedFuture(null);
        }
    };

    void offer(Audience reader, @Nullable Component reason);

    CompletableFuture<Void> answer(Guest guest, String code);
}
