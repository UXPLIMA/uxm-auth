package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.concurrent.CompletableFuture;

public interface RecoveryOffer {

    RecoveryOffer NONE = new RecoveryOffer() {
        @Override
        public CompletableFuture<Void> forgot(Guest guest) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> recover(Guest guest, String code, String fresh) {
            return CompletableFuture.completedFuture(null);
        }
    };

    CompletableFuture<Void> forgot(Guest guest);

    CompletableFuture<Void> recover(Guest guest, String code, String fresh);
}
