package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.concurrent.CompletableFuture;

import org.bukkit.command.CommandSender;

public interface DatabaseActions {

    DatabaseActions NONE = new DatabaseActions() {
        @Override
        public CompletableFuture<Void> move(CommandSender sender) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> scheme(CommandSender sender, String scheme) {
            return CompletableFuture.completedFuture(null);
        }
    };

    CompletableFuture<Void> move(CommandSender sender);

    CompletableFuture<Void> scheme(CommandSender sender, String scheme);
}
