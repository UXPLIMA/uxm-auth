package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import com.uxplima.auth.adapter.outbound.AuthSettings;

public interface Guest {

    UUID id();

    OptionalLong opening();

    String name();

    String address();

    Audience audience();

    boolean may(String permission);

    void fire(AuthSettings.Moment moment);

    void kick(Component reason);

    void letIn(AuthSettings.Moment moment);

    void release();

    <T> CompletableFuture<Void> after(CompletableFuture<T> work, Consumer<T> then);
}
