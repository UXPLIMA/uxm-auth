package com.uxplima.auth.adapter.outbound;

import java.util.Objects;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.uxmlib.text.message.Messages;

public final class RefusalWords {

    private RefusalWords() {}

    public static Component of(Messages messages, Audience reader, String reason, Keys fallback) {
        Objects.requireNonNull(messages, "messages");
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(fallback, "fallback");
        return Objects.requireNonNull(reason, "reason").isBlank()
                ? messages.render(reader, fallback)
                : Component.text(reason);
    }
}
