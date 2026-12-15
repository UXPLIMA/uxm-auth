package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.entity.Player;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.hold.ScreenOffer;
import com.uxplima.auth.paper.adapter.inbound.screen.CaptchaScreen;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.PlayerOnly;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;
import com.uxplima.uxmlib.text.message.Messages;

@FromConfig(value = CaptchaCommand.KEY, fallbackName = "captcha", description = "Answer the captcha")
public final class CaptchaCommand {

    public static final String KEY = "captcha";

    private final CaptchaScreen captcha;
    private final Function<UUID, Optional<AuthState>> states;
    private final ScreenOffer next;
    private final Messages messages;

    public CaptchaCommand(
            CaptchaScreen captcha, Function<UUID, Optional<AuthState>> states, ScreenOffer next, Messages messages) {
        this.captcha = Objects.requireNonNull(captcha, "captcha");
        this.states = Objects.requireNonNull(states, "states");
        this.next = Objects.requireNonNull(next, "next");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Subcommand("")
    @Permission("uxmauth.captcha")
    @PlayerOnly
    public void answer(Sender sender, @Arg(value = "code", optional = true) String code) {
        answer((Player) sender.bukkit(), code);
    }

    void answer(Player player, String code) {
        UUID id = player.getUniqueId();
        if (!captcha.waiting(id)) {
            messages.send(player, Keys.CAPTCHA_NOTHING);
            return;
        }
        if (code.isEmpty()) {
            messages.send(player, Keys.CAPTCHA_USAGE);
            return;
        }
        if (!captcha.solve(id, code)) {
            captcha.offer(player, id, messages.render(player, Keys.CAPTCHA_WRONG));
            return;
        }
        messages.send(player, Keys.CAPTCHA_SOLVED);
        states.apply(id).ifPresent(state -> next.offer(player, state));
    }
}
