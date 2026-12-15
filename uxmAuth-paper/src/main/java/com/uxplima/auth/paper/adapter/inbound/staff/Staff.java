package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.concurrent.CompletableFuture;

import org.bukkit.command.CommandSender;

public interface Staff {

    Staff NONE = new Staff() {
        @Override
        public CompletableFuture<Void> info(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> history(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }
    };

    CompletableFuture<Void> info(CommandSender sender, String name);

    CompletableFuture<Void> history(CommandSender sender, String name);
}
