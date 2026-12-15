package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.UUID;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import org.jspecify.annotations.Nullable;

@FunctionalInterface
public interface CaptchaOffer {

    CaptchaOffer NONE = (reader, id, reason) -> {};

    void offer(Audience reader, UUID id, @Nullable Component reason);
}
