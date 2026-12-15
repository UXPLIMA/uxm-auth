package com.uxplima.auth.paper.adapter.outbound.effect;

import java.time.Duration;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Level;

import org.bukkit.Server;
import org.bukkit.entity.Player;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.minimessage.MiniMessage;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.paper.adapter.inbound.hold.MomentRunner;
import com.uxplima.uxmlib.condition.ItemStore;
import com.uxplima.uxmlib.condition.Wallet;
import com.uxplima.uxmlib.condition.action.ActionContext;
import com.uxplima.uxmlib.condition.action.ActionCostException;
import com.uxplima.uxmlib.condition.action.ActionList;
import com.uxplima.uxmlib.condition.wallet.BridgedWallet;
import com.uxplima.uxmlib.condition.wallet.Economies;
import com.uxplima.uxmlib.content.Operands;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;
import org.jspecify.annotations.Nullable;

public final class AuthMoments implements MomentRunner {

    private static final String KEY_MARK = "@";

    private static final String BROADCAST = "[broadcast]";

    private final Server server;
    private final Scheduler scheduler;
    private final Messages messages;
    private final Styler styler;
    private final Supplier<AuthSettings.Effects> effects;
    private final Wallet wallet;
    private final Function<UUID, Optional<Duration>> timeLeft;
    private final BiConsumer<Player, BossBar> barShown;

    public AuthMoments(
            Server server,
            Scheduler scheduler,
            Messages messages,
            Styler styler,
            Supplier<AuthSettings.Effects> effects) {
        this(server, scheduler, messages, styler, effects, id -> Optional.empty());
    }

    public AuthMoments(
            Server server,
            Scheduler scheduler,
            Messages messages,
            Styler styler,
            Supplier<AuthSettings.Effects> effects,
            Function<UUID, Optional<Duration>> timeLeft) {
        this(server, scheduler, messages, styler, effects, timeLeft, (player, bar) -> {});
    }

    public AuthMoments(
            Server server,
            Scheduler scheduler,
            Messages messages,
            Styler styler,
            Supplier<AuthSettings.Effects> effects,
            Function<UUID, Optional<Duration>> timeLeft,
            BiConsumer<Player, BossBar> barShown) {
        this.barShown = Objects.requireNonNull(barShown, "barShown");
        this.timeLeft = Objects.requireNonNull(timeLeft, "timeLeft");
        this.server = Objects.requireNonNull(server, "server");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.styler = Objects.requireNonNull(styler, "styler");
        this.effects = Objects.requireNonNull(effects, "effects");
        this.wallet = BridgedWallet.ofServer(Economies.vault(), System.getLogger("uxmAuth"));
    }

    @Override
    public void fire(Player player, AuthSettings.Moment moment) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(moment, "moment");
        try {
            runAll(player, moment);
        } catch (RuntimeException failed) {
            server.getLogger()
                    .log(Level.WARNING, "The effects of the " + moment.name() + " moment stopped part way", failed);
        }
    }

    private void runAll(Player player, AuthSettings.Moment moment) {
        List<String> lines = effects.get().of(moment);
        if (lines.isEmpty()) {
            return;
        }
        ActionContext forThePlayer = contextFor(player, server, player);
        for (String line : lines) {
            if (namesAKey(line) && reachesEverybody(line)) {
                for (Player viewer : server.getOnlinePlayers()) {
                    runOne(line, contextFor(player, viewer, viewer));
                }
                continue;
            }
            runOne(line, forThePlayer);
        }
    }

    private static boolean namesAKey(String line) {
        int close = line.indexOf(']');
        return close >= 0 && line.substring(close + 1).strip().startsWith(KEY_MARK);
    }

    private static boolean reachesEverybody(String line) {
        int close = line.indexOf(']');
        return close >= 0 && line.substring(0, close + 1).strip().equals(BROADCAST);
    }

    private void runOne(String line, ActionContext context) {
        try {
            ActionList.parse(List.of(line)).run(context);
        } catch (IllegalArgumentException unreadable) {
            server.getLogger()
                    .warning("This line of an effects list cannot be read, so it did nothing: " + line + " ("
                            + unreadable.getMessage() + ")");
        } catch (ActionCostException unaffordable) {
            server.getLogger()
                    .fine("This line of an effects list asked for a cost the player could not pay: " + line + " ("
                            + unaffordable.getMessage() + ")");
        } catch (RuntimeException failed) {
            server.getLogger().log(Level.WARNING, "This line of an effects list failed: " + line, failed);
        }
    }

    private String resolve(@Nullable Player player, String template) {
        String filled = player == null
                ? template
                : template.replace("%player_name%", player.getName())
                        .replace("%player_uuid%", player.getUniqueId().toString())
                        .replace("%uxmauth_time_left%", secondsLeft(player.getUniqueId()));
        return Operands.standard().resolve(player, filled);
    }

    private String secondsLeft(UUID id) {
        long millis = timeLeft.apply(id).map(Duration::toMillis).orElse(0L);
        return String.valueOf((millis + 999) / 1000);
    }

    private ActionContext contextFor(Player player, Audience room, Player reader) {
        return ActionContext.builder(this::resolve)
                .player(player)
                .style(line -> styler.tokens(line, messages.localeOf(reader)))
                .words(path -> MiniMessage.miniMessage().serialize(messages.render(reader, MessageKey.of(path, path))))
                .perReader(
                        (each, path) ->
                                MiniMessage.miniMessage().serialize(messages.render(each, MessageKey.of(path, path))),
                        (each, line) -> styler.tokens(line, messages.localeOf(each)))
                .itemStore(ItemStore.inventory())
                .wallet(wallet)
                .broadcast(room)
                .consoleSink(line -> scheduler.global(() -> server.dispatchCommand(server.getConsoleSender(), line)))
                .playerSink(line -> server.dispatchCommand(player, line))
                .later((delay, what) -> scheduler.entityLater(player, delay, what))
                .barShown(barShown)
                .build();
    }
}
