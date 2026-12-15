package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.Objects;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.bukkit.entity.Player;

import com.uxplima.auth.adapter.outbound.ScreenSettings;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.hold.ScreenOffer;
import com.uxplima.uxmlib.text.message.MessageKey;
import org.jspecify.annotations.Nullable;

public final class InWorldScreens implements ScreenOffer {

    @Override
    public void withdraw(Player player) {
        shower.close(player);
    }

    private final Supplier<ScreenSettings> settings;
    private final AuthScreens screens;
    private final Predicate<UUID> sentToTheWorld;
    private final BiConsumer<Player, Runnable> later;
    private final Predicate<Player> stillWaiting;
    private final ScreenShower shower;
    private final CaptchaScreen captcha;
    private final FactorOffer factor;
    private final BiConsumer<Player, MessageKey> tell;

    public InWorldScreens(
            Supplier<ScreenSettings> settings,
            AuthScreens screens,
            Predicate<UUID> sentToTheWorld,
            BiConsumer<Player, Runnable> later,
            Predicate<Player> stillWaiting,
            ScreenShower shower,
            CaptchaScreen captcha) {
        this(settings, screens, sentToTheWorld, later, stillWaiting, shower, captcha, FactorOffer.NONE);
    }

    public InWorldScreens(
            Supplier<ScreenSettings> settings,
            AuthScreens screens,
            Predicate<UUID> sentToTheWorld,
            BiConsumer<Player, Runnable> later,
            Predicate<Player> stillWaiting,
            ScreenShower shower,
            CaptchaScreen captcha,
            FactorOffer factor) {
        this(settings, screens, sentToTheWorld, later, stillWaiting, shower, captcha, factor, (player, key) -> {});
    }

    public InWorldScreens(
            Supplier<ScreenSettings> settings,
            AuthScreens screens,
            Predicate<UUID> sentToTheWorld,
            BiConsumer<Player, Runnable> later,
            Predicate<Player> stillWaiting,
            ScreenShower shower,
            CaptchaScreen captcha,
            FactorOffer factor,
            BiConsumer<Player, MessageKey> tell) {
        this.tell = Objects.requireNonNull(tell, "tell");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.screens = Objects.requireNonNull(screens, "screens");
        this.sentToTheWorld = Objects.requireNonNull(sentToTheWorld, "sentToTheWorld");
        this.later = Objects.requireNonNull(later, "later");
        this.stillWaiting = Objects.requireNonNull(stillWaiting, "stillWaiting");
        this.shower = Objects.requireNonNull(shower, "shower");
        this.captcha = Objects.requireNonNull(captcha, "captcha");
        this.factor = Objects.requireNonNull(factor, "factor");
    }

    @Override
    public void offer(Player player, AuthState state) {
        if (state instanceof AuthState.Unregistered) {
            screens.rulesInChat(player).forEach(player::sendMessage);
        }
        if (settings.get().waitingRoom() == ScreenSettings.WaitingRoom.DIALOG
                && sentToTheWorld.test(player.getUniqueId())) {
            return;
        }
        later.accept(player, () -> {
            if (!player.isOnline() || !stillWaiting.test(player)) {
                return;
            }
            if (captcha.stands(player.getUniqueId(), state)) {
                captcha.offer(player, player.getUniqueId(), null);
                return;
            }
            if (settings.get().chatInput() && askedInChat(player, state)) {
                return;
            }
            switch (state) {
                case AuthState.Unregistered unregistered -> shower.show(player, screens.register(player, null));
                case AuthState.Registered registered -> shower.show(player, screens.login(player, null));
                case AuthState.Replacing replacing -> shower.show(player, screens.replace(player, replacing.why()));
                case AuthState.SecondFactor waiting -> factor.offer(player, null);
                case AuthState.SettingUp held -> {}
                case AuthState.Authenticated authenticated -> {}
            }
        });
    }

    private boolean askedInChat(Player player, AuthState state) {
        @Nullable Keys key =
                switch (state) {
                    case AuthState.Unregistered unregistered -> Keys.CHAT_REGISTER_PASSWORD;
                    case AuthState.Registered registered -> Keys.CHAT_LOGIN_PASSWORD;
                    case AuthState.SecondFactor waiting -> Keys.CHAT_CODE;
                    default -> null;
                };
        if (key == null) {
            return false;
        }
        tell.accept(player, key);
        return true;
    }
}
