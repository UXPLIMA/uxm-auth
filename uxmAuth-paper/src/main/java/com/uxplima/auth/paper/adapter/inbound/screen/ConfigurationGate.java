package com.uxplima.auth.paper.adapter.inbound.screen;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

import io.papermc.paper.connection.PlayerConfigurationConnection;
import io.papermc.paper.event.connection.configuration.AsyncPlayerConnectionConfigureEvent;
import io.papermc.paper.event.player.PlayerCustomClickEvent;

import net.kyori.adventure.text.Component;

import com.destroystokyo.paper.ClientOption;
import com.destroystokyo.paper.event.player.PlayerConnectionCloseEvent;
import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.adapter.outbound.ScreenSettings;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.hold.DialogWaits;
import com.uxplima.auth.paper.adapter.inbound.hold.Welcomes;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class ConfigurationGate implements Listener, DialogWaits {

    public enum Outcome {
        IN,
        WORLD,
        KICKED,
        CLOSED,
        TIMEOUT
    }

    record Waiting(
            PlayerConfigurationConnection connection,
            ConnectingAudience reader,
            long opening,
            AuthState state,
            CompletableFuture<Outcome> done) {}

    private static final Duration SAFETY = Duration.ofSeconds(5);

    private final Sessions sessions;
    private final Supplier<ScreenSettings> settings;
    private final Supplier<AuthSettings.Timeouts> timeouts;
    private final AuthScreens screens;
    private final ScreenAnswers answers;
    private final ScreenShower shower;
    private final Messages messages;
    private final Predicate<UUID> showsDialogs;
    private final Predicate<UUID> readsForms;
    private final Predicate<String> everyoneHolds;
    private final Welcomes welcomes;
    private final Logger logger;
    private final UnansweredPresses unanswered;
    private final Map<UUID, Waiting> waiting = new ConcurrentHashMap<>();
    private final Set<UUID> toTheWorld = ConcurrentHashMap.newKeySet();

    public ConfigurationGate(
            Sessions sessions,
            Supplier<ScreenSettings> settings,
            Supplier<AuthSettings.Timeouts> timeouts,
            AuthScreens screens,
            ScreenAnswers answers,
            ScreenShower shower,
            Messages messages,
            Predicate<UUID> showsDialogs,
            Predicate<UUID> readsForms,
            Predicate<String> everyoneHolds,
            Welcomes welcomes,
            Logger logger) {
        this(
                sessions,
                settings,
                timeouts,
                screens,
                answers,
                shower,
                messages,
                showsDialogs,
                readsForms,
                everyoneHolds,
                welcomes,
                logger,
                new UnansweredPresses(shower, logger));
    }

    public ConfigurationGate(
            Sessions sessions,
            Supplier<ScreenSettings> settings,
            Supplier<AuthSettings.Timeouts> timeouts,
            AuthScreens screens,
            ScreenAnswers answers,
            ScreenShower shower,
            Messages messages,
            Predicate<UUID> showsDialogs,
            Predicate<UUID> readsForms,
            Predicate<String> everyoneHolds,
            Welcomes welcomes,
            Logger logger,
            UnansweredPresses unanswered) {
        this.unanswered = Objects.requireNonNull(unanswered, "unanswered");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.timeouts = Objects.requireNonNull(timeouts, "timeouts");
        this.screens = Objects.requireNonNull(screens, "screens");
        this.answers = Objects.requireNonNull(answers, "answers");
        this.shower = Objects.requireNonNull(shower, "shower");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.showsDialogs = Objects.requireNonNull(showsDialogs, "showsDialogs");
        this.readsForms = Objects.requireNonNull(readsForms, "readsForms");
        this.everyoneHolds = Objects.requireNonNull(everyoneHolds, "everyoneHolds");
        this.welcomes = Objects.requireNonNull(welcomes, "welcomes");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @EventHandler
    public void onConfigure(AsyncPlayerConnectionConfigureEvent event) {
        PlayerConfigurationConnection connection = event.getConnection();
        Optional<CompletableFuture<Outcome>> wait = open(connection);
        if (wait.isEmpty()) {
            return;
        }
        Outcome outcome = await(wait.get());
        if (outcome == Outcome.TIMEOUT) {
            connection.disconnect(messages.render(reader(connection), Keys.KICK_TIMEOUT));
        }
    }

    @EventHandler
    public void onClose(PlayerConnectionCloseEvent event) {
        UUID id = event.getPlayerUniqueId();
        Waiting entry = waiting.get(id);
        if (entry != null && entry.connection().isConnected()) {
            return;
        }
        toTheWorld.remove(id);
        if (entry != null && waiting.remove(id, entry)) {
            entry.done().complete(Outcome.CLOSED);
            welcomes.forget(id);
        }
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent event) {
        if (PaperScreens.NAMESPACE.equals(event.getIdentifier().namespace())
                && event.getCommonConnection() instanceof PlayerConfigurationConnection connection) {
            CompletableFuture<Void> unused = answer(
                    connection,
                    event.getIdentifier().value(),
                    ScreenClickListener.answerOf(event.getDialogResponseView()));
        }
    }

    public boolean sentToTheWorld(UUID connection) {
        return toTheWorld.contains(Objects.requireNonNull(connection, "connection"));
    }

    public Optional<InetAddress> waitingFrom(UUID connection) {
        Waiting entry = waiting.get(Objects.requireNonNull(connection, "connection"));
        if (entry != null && !entry.connection().isConnected()) {
            if (waiting.remove(connection, entry)) {
                entry.done().complete(Outcome.CLOSED);
                welcomes.forget(connection);
            }
            return Optional.empty();
        }
        InetSocketAddress address = entry == null ? null : entry.connection().getClientAddress();
        return Optional.ofNullable(address == null ? null : address.getAddress());
    }

    @Override
    public Optional<String> address(UUID connection) {
        Waiting entry = waiting.get(Objects.requireNonNull(connection, "connection"));
        return entry == null ? Optional.empty() : Optional.of(new ConnectingGuest(entry, this).address());
    }

    @Override
    public boolean waitsAs(String name) {
        Objects.requireNonNull(name, "name");
        return waiting.values().stream()
                .map(entry -> entry.connection().getProfile().getName())
                .anyMatch(name::equalsIgnoreCase);
    }

    @Override
    public boolean letIn(UUID connection, AuthSettings.Moment moment) {
        Objects.requireNonNull(moment, "moment");
        Waiting entry = waiting.get(Objects.requireNonNull(connection, "connection"));
        if (entry == null) {
            return false;
        }
        letIn(entry, moment);
        return true;
    }

    @Override
    public boolean sendAway(UUID connection, MessageKey reason) {
        Objects.requireNonNull(reason, "reason");
        Waiting entry = waiting.get(Objects.requireNonNull(connection, "connection"));
        if (entry == null) {
            return false;
        }
        new ConnectingGuest(entry, this).kick(messages.render(entry.reader(), reason));
        return true;
    }

    Optional<CompletableFuture<Outcome>> open(PlayerConfigurationConnection connection) {
        Objects.requireNonNull(connection, "connection");
        UUID id = connection.getProfile().getId();
        if (id == null || settings.get().waitingRoom() != ScreenSettings.WaitingRoom.DIALOG) {
            return Optional.empty();
        }
        Sessions.Held held = sessions.held(id).orElse(null);
        if (held == null || held.state() instanceof AuthState.Authenticated) {
            return Optional.empty();
        }
        AuthState state = held.state();
        if (readsForms.test(id)) {
            return Optional.empty();
        }
        if (!showsDialogs.test(id)) {
            toTheWorld.add(id);
            return Optional.empty();
        }
        CompletableFuture<Outcome> done = new CompletableFuture<>();
        Waiting entry = new Waiting(connection, reader(connection), held.generation(), state, done);
        if (waiting.putIfAbsent(id, entry) != null) {
            connection.disconnect(messages.render(entry.reader(), Keys.KICK_ALREADY_ONLINE));
            return Optional.empty();
        }
        CompletableFuture<Outcome> unused = done.whenComplete((outcome, failure) -> {
            waiting.remove(id, entry);
            answers.forget(id);
        });
        done.completeOnTimeout(Outcome.TIMEOUT, limit(state).toMillis(), TimeUnit.MILLISECONDS);
        shower.show(entry.reader(), firstScreen(entry));
        return Optional.of(done);
    }

    CompletableFuture<Void> answer(
            PlayerConfigurationConnection connection, String action, ScreenAnswers.Answer answer) {
        UUID id = connection.getProfile().getId();
        Waiting entry = id == null ? null : waiting.get(id);
        Optional<UnansweredPresses.Dropped> dropped =
                UnansweredPresses.dropFor(entry != null, entry != null && entry.connection() == connection);
        if (dropped.isPresent()) {
            String name = connection.getProfile().getName();
            unanswered.dropped(
                    connection.getAudience(),
                    name == null ? "?" : name,
                    entry == null ? OptionalLong.empty() : OptionalLong.of(entry.opening()),
                    dropped.get());
            return CompletableFuture.completedFuture(null);
        }
        return answers.answer(new ConnectingGuest(Objects.requireNonNull(entry, "entry"), this), action, answer);
    }

    void letIn(Waiting entry, AuthSettings.Moment moment) {
        welcomes.keep(entry.reader().id(), moment);
        entry.done().complete(Outcome.IN);
    }

    void release(Waiting entry) {
        toTheWorld.add(entry.reader().id());
        entry.done().complete(Outcome.WORLD);
    }

    void kicked(Waiting entry) {
        entry.done().complete(Outcome.KICKED);
    }

    boolean everyoneHolds(String permission) {
        return everyoneHolds.test(permission);
    }

    void showAgain(Waiting entry, Component reason) {
        shower.show(entry.reader(), screenFor(entry, reason));
    }

    Messages messages() {
        return messages;
    }

    Logger logger() {
        return logger;
    }

    private Outcome await(CompletableFuture<Outcome> done) {
        AuthSettings.Timeouts now = timeouts.get();
        long bound = Math.max(now.register().toMillis(), now.login().toMillis()) + SAFETY.toMillis();
        try {
            return done.get(bound, TimeUnit.MILLISECONDS);
        } catch (TimeoutException late) {
            return Outcome.TIMEOUT;
        } catch (InterruptedException stopped) {
            Thread.currentThread().interrupt();
            return Outcome.CLOSED;
        } catch (ExecutionException failed) {
            logger.log(Level.WARNING, "The dialog before the world ended with an error", failed.getCause());
            return Outcome.CLOSED;
        }
    }

    private DialogSpec firstScreen(Waiting entry) {
        return screenFor(entry, null);
    }

    private DialogSpec screenFor(Waiting entry, @Nullable Component reason) {
        return switch (entry.state()) {
            case AuthState.Unregistered unregistered -> screens.register(entry.reader(), reason);
            case AuthState.SecondFactor waiting -> screens.code(entry.reader(), reason);
            default -> screens.login(entry.reader(), reason);
        };
    }

    private Duration limit(AuthState state) {
        AuthSettings.Timeouts now = timeouts.get();
        return state instanceof AuthState.Unregistered ? now.register() : now.login();
    }

    private static ConnectingAudience reader(PlayerConfigurationConnection connection) {
        UUID id = Objects.requireNonNull(connection.getProfile().getId(), "id");
        return new ConnectingAudience(id, connection.getAudience(), clientLocale(connection));
    }

    private static @Nullable Locale clientLocale(PlayerConfigurationConnection connection) {
        String written = connection.getClientOption(ClientOption.LOCALE);
        return written == null || written.isBlank() ? null : Locale.forLanguageTag(written.replace('_', '-'));
    }
}
