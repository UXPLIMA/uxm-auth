package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.concurrent.CompletableFuture;

import org.bukkit.command.CommandSender;

import com.uxplima.auth.application.staff.ResolveConflict;

public interface StaffActions {

    StaffActions NONE = new StaffActions() {
        @Override
        public CompletableFuture<Void> forceLogin(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> unban(CommandSender sender, String address) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> unregister(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> setPassword(CommandSender sender, String name, String password) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> forceRegister(CommandSender sender, String name, String password) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> disableFactor(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> markPremium(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> markCracked(CommandSender sender, String name) {
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletableFuture<Void> resolve(CommandSender sender, String name, ResolveConflict.Side side) {
            return CompletableFuture.completedFuture(null);
        }
    };

    CompletableFuture<Void> forceLogin(CommandSender sender, String name);

    CompletableFuture<Void> unban(CommandSender sender, String address);

    CompletableFuture<Void> unregister(CommandSender sender, String name);

    CompletableFuture<Void> setPassword(CommandSender sender, String name, String password);

    CompletableFuture<Void> forceRegister(CommandSender sender, String name, String password);

    CompletableFuture<Void> disableFactor(CommandSender sender, String name);

    CompletableFuture<Void> markPremium(CommandSender sender, String name);

    CompletableFuture<Void> markCracked(CommandSender sender, String name);

    CompletableFuture<Void> resolve(CommandSender sender, String name, ResolveConflict.Side side);
}
