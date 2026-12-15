package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerChatEvent;

import io.papermc.paper.event.player.AsyncChatEvent;

import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class ChatAnswers implements Listener {

    public record Answers(
            BiFunction<Player, String, CompletableFuture<Void>> login,
            Register register,
            BiFunction<Player, String, CompletableFuture<Void>> code,
            BiFunction<Player, String, CompletableFuture<Void>> captcha) {

        public Answers {
            Objects.requireNonNull(login, "login");
            Objects.requireNonNull(register, "register");
            Objects.requireNonNull(code, "code");
            Objects.requireNonNull(captcha, "captcha");
        }

        public static Answers of(
                LoginCommand login,
                RegisterCommand register,
                TwoFactorCommand factor,
                CaptchaCommand captcha,
                Scheduler scheduler) {
            Objects.requireNonNull(login, "login");
            Objects.requireNonNull(register, "register");
            Objects.requireNonNull(factor, "factor");
            Objects.requireNonNull(captcha, "captcha");
            Objects.requireNonNull(scheduler, "scheduler");
            return new Answers(login::attempt, register::attempt, factor::answer, (player, typed) -> {
                CompletableFuture<Void> done = new CompletableFuture<>();
                scheduler.entity(player, () -> {
                    try {
                        captcha.answer(player, typed);
                    } finally {
                        done.complete(null);
                    }
                });
                return done;
            });
        }
    }

    @FunctionalInterface
    public interface Register {
        CompletableFuture<Void> attempt(Player player, String password, String repeat);
    }

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();

    private final Sessions sessions;
    private final BooleanSupplier on;
    private final BooleanSupplier asksTwice;
    private final Answers answers;
    private final Predicate<UUID> captchaWaiting;
    private final Messages messages;

    private final Map<UUID, String> firsts = new ConcurrentHashMap<>();

    public ChatAnswers(
            Sessions sessions,
            BooleanSupplier on,
            BooleanSupplier asksTwice,
            Answers answers,
            Predicate<UUID> captchaWaiting,
            Messages messages) {
        this.captchaWaiting = Objects.requireNonNull(captchaWaiting, "captchaWaiting");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.on = Objects.requireNonNull(on, "on");
        this.asksTwice = Objects.requireNonNull(asksTwice, "asksTwice");
        this.answers = Objects.requireNonNull(answers, "answers");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onChat(AsyncChatEvent event) {
        Player player = event.getPlayer();
        if (!asks(player)) {
            return;
        }
        event.setCancelled(true);
        event.viewers().clear();
        Optional<CompletableFuture<Void>> unused = take(player, PLAIN.serialize(event.message()));
    }

    @EventHandler(priority = EventPriority.LOWEST)
    @SuppressWarnings("deprecation")
    public void onLegacyChat(AsyncPlayerChatEvent event) {
        if (asks(event.getPlayer())) {
            event.setCancelled(true);
            event.getRecipients().clear();
        }
    }

    public Optional<CompletableFuture<Void>> take(Player player, String line) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(line, "line");
        if (!asks(player)) {
            return Optional.empty();
        }
        forgetTheGone();
        String typed = line.strip();
        if (captchaWaiting.test(player.getUniqueId())) {
            return Optional.of(answers.captcha().apply(player, typed));
        }
        AuthState state = sessions.state(player.getUniqueId()).orElseThrow();
        return Optional.of(
                switch (state) {
                    case AuthState.Unregistered unregistered -> register(player, typed);
                    case AuthState.Registered registered -> answers.login().apply(player, typed);
                    case AuthState.SecondFactor waiting -> answers.code().apply(player, typed);
                    default -> CompletableFuture.completedFuture(null);
                });
    }

    private boolean asks(Player player) {
        return on.getAsBoolean()
                && sessions.state(player.getUniqueId())
                        .filter(state -> !(state instanceof AuthState.Authenticated))
                        .isPresent();
    }

    private CompletableFuture<Void> register(Player player, String typed) {
        if (!asksTwice.getAsBoolean()) {
            return answers.register().attempt(player, typed, "");
        }
        AtomicReference<@Nullable String> first = new AtomicReference<>();
        firsts.compute(player.getUniqueId(), (key, before) -> {
            first.set(before);
            return before == null ? typed : null;
        });
        String earlier = first.get();
        if (earlier == null) {
            messages.send(player, Keys.CHAT_REGISTER_REPEAT);
            return CompletableFuture.completedFuture(null);
        }
        return answers.register().attempt(player, earlier, typed);
    }

    private void forgetTheGone() {
        for (UUID id : firsts.keySet()) {
            firsts.compute(id, (key, first) -> sessions.state(key).isPresent() ? first : null);
        }
    }

    int waiting() {
        return firsts.size();
    }
}
