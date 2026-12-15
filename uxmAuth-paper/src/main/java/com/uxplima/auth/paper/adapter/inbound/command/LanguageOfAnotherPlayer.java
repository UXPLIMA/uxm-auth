package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;

import org.bukkit.command.CommandSender;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.language.LanguageChoices;
import com.uxplima.uxmlib.text.language.LanguageNames;
import com.uxplima.uxmlib.text.message.Messages;

public final class LanguageOfAnotherPlayer {

    private final Messages messages;

    private final LanguageChoices choices;

    private final Supplier<Optional<Locale>> forced;

    public LanguageOfAnotherPlayer(Messages messages, LanguageChoices choices, Supplier<Optional<Locale>> forced) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.choices = Objects.requireNonNull(choices, "choices");
        this.forced = Objects.requireNonNull(forced, "forced");
    }

    public void set(CommandSender operator, String name, String language) {
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(language, "language");
        Optional<Locale> wanted = choices.parse(language);
        if (wanted.isEmpty()) {
            messages.send(
                    operator,
                    Keys.LANGUAGE_UNKNOWN,
                    Text.placeholder("input", language),
                    Text.component("languages", available(operator)));
            return;
        }
        Locale locale = wanted.get();
        String written = LanguageNames.of(locale);
        switch (choices.named(name)) {
            case LanguageChoices.Named.Unknown unknown -> sayNobody(operator, unknown);
            case LanguageChoices.Named.Online online -> {
                choices.choose(online.player().getUniqueId(), locale);
                messages.send(online.player(), Keys.LANGUAGE_CHANGED, Text.placeholder("language", written));
                messages.send(
                        operator,
                        Keys.LANGUAGE_SET_PLAYER,
                        Text.placeholder("player", online.player().getName()),
                        Text.placeholder("language", written));
                sayWhenForced(operator);
            }
            case LanguageChoices.Named.Away away -> {
                choices.choose(away.id(), locale);
                messages.send(
                        operator,
                        Keys.LANGUAGE_SET_PLAYER_AWAY,
                        Text.placeholder("player", away.name()),
                        Text.placeholder("language", written));
                sayWhenForced(operator);
            }
        }
    }

    public void reset(CommandSender operator, String name) {
        Objects.requireNonNull(operator, "operator");
        Objects.requireNonNull(name, "name");
        switch (choices.named(name)) {
            case LanguageChoices.Named.Unknown unknown -> sayNobody(operator, unknown);
            case LanguageChoices.Named.Online online -> {
                choices.reset(online.player().getUniqueId());
                messages.send(online.player(), Keys.LANGUAGE_RESET);
                messages.send(
                        operator,
                        Keys.LANGUAGE_RESET_PLAYER,
                        Text.placeholder("player", online.player().getName()));
            }
            case LanguageChoices.Named.Away away -> {
                choices.reset(away.id());
                messages.send(operator, Keys.LANGUAGE_RESET_PLAYER_AWAY, Text.placeholder("player", away.name()));
            }
        }
    }

    private void sayNobody(CommandSender operator, LanguageChoices.Named.Unknown unknown) {
        messages.send(operator, Keys.LANGUAGE_UNKNOWN_PLAYER, Text.placeholder("input", unknown.typed()));
    }

    private void sayWhenForced(CommandSender operator) {
        forced.get()
                .ifPresent(language -> messages.send(
                        operator,
                        Keys.LANGUAGE_FORCED_ANYWAY,
                        Text.placeholder("language", LanguageNames.of(language))));
    }

    private Component available(Audience reader) {
        Component separator = messages.render(reader, Keys.LANGUAGE_SEPARATOR);
        return Component.join(
                JoinConfiguration.separator(separator),
                choices.available().stream()
                        .map(locale -> Component.text(LanguageNames.of(locale)))
                        .toList());
    }
}
