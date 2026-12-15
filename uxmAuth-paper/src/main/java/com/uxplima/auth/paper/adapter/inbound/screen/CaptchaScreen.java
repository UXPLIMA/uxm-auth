package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.Objects;
import java.util.UUID;

import org.bukkit.entity.Player;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.protection.Captchas;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class CaptchaScreen implements CaptchaOffer {

    @FunctionalInterface
    public interface Hand {
        Hand NONE = (player, code) -> false;

        boolean give(Player player, String code);

        default void forget(UUID id) {}
    }

    private final Captchas captchas;
    private final AuthScreens screens;
    private final ScreenShower shower;
    private final Messages messages;
    private final Hand hand;

    public CaptchaScreen(Captchas captchas, AuthScreens screens, ScreenShower shower, Messages messages, Hand hand) {
        this.captchas = Objects.requireNonNull(captchas, "captchas");
        this.screens = Objects.requireNonNull(screens, "screens");
        this.shower = Objects.requireNonNull(shower, "shower");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.hand = Objects.requireNonNull(hand, "hand");
    }

    public boolean stands(UUID id, AuthState state) {
        Objects.requireNonNull(id, "id");
        return switch (Objects.requireNonNull(state, "state")) {
            case AuthState.Unregistered unregistered -> captchas.blocksRegistration(id);
            case AuthState.Registered waiting ->
                captchas.blocks(id, waiting.account().name());
            case AuthState.Replacing replacing -> false;
            case AuthState.SecondFactor waiting -> false;
            case AuthState.SettingUp held -> false;
            case AuthState.Authenticated authenticated -> false;
        };
    }

    @Override
    public void offer(Audience reader, UUID id, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        String code = captchas.show(Objects.requireNonNull(id, "id"));
        if (reader instanceof Player player && hand.give(player, code)) {
            shower.close(player);
            if (reason != null) {
                player.sendMessage(reason);
            }
            messages.send(player, screens.answersInChat() ? Keys.CAPTCHA_MAP_CHAT : Keys.CAPTCHA_MAP);
            return;
        }
        shower.show(reader, screens.captcha(reader, code, reason));
    }

    public boolean waiting(UUID id) {
        return captchas.code(Objects.requireNonNull(id, "id")).isPresent();
    }

    public void forget(UUID id) {
        captchas.forget(Objects.requireNonNull(id, "id"));
        hand.forget(id);
    }

    public boolean solve(UUID id, String typed) {
        return captchas.solve(Objects.requireNonNull(id, "id"), Objects.requireNonNull(typed, "typed"));
    }
}
