package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;

import net.kyori.adventure.audience.Audience;

import com.uxplima.uxmlib.text.language.LanguageService;
import com.uxplima.uxmlib.text.language.LanguageSettings;
import com.uxplima.uxmlib.text.language.PlayerLanguages;
import com.uxplima.uxmlib.text.message.LocaleSource;

public final class ConnectingLocales implements LocaleSource {

    private final LocaleSource players;
    private final Supplier<LanguageSettings> settings;
    private final PlayerLanguages store;
    private final Supplier<Optional<LanguageService>> service;

    public ConnectingLocales(
            LocaleSource players,
            Supplier<LanguageSettings> settings,
            PlayerLanguages store,
            Supplier<Optional<LanguageService>> service) {
        this.players = Objects.requireNonNull(players, "players");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.store = Objects.requireNonNull(store, "store");
        this.service = Objects.requireNonNull(service, "service");
    }

    @Override
    public Locale defaultLocale() {
        return players.defaultLocale();
    }

    @Override
    public Locale localeOf(Audience viewer) {
        Objects.requireNonNull(viewer, "viewer");
        if (!(viewer instanceof ConnectingAudience connecting)) {
            return players.localeOf(viewer);
        }
        LanguageSettings now = settings.get();
        UUID id = connecting.id();
        return now.forcedLocale()
                .or(() -> service.get().flatMap(provider -> provider.languageOf(id)))
                .or(() -> store.chosen(id))
                .or(() -> now.followClient() ? fromClient(connecting) : Optional.empty())
                .orElseGet(now::defaultLocale);
    }

    private Optional<Locale> fromClient(ConnectingAudience connecting) {
        UUID id = connecting.id();
        return connecting
                .client()
                .or(() -> service.get().flatMap(provider -> provider.lastClientLanguageOf(id)))
                .or(() -> store.lastClient(id));
    }
}
