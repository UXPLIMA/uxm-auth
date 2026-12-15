package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

import io.papermc.paper.connection.PlayerGameConnection;
import io.papermc.paper.dialog.DialogResponseView;
import io.papermc.paper.event.player.PlayerCustomClickEvent;

import com.uxplima.uxmlib.scheduler.Scheduler;
import org.jspecify.annotations.Nullable;

public final class ScreenClickListener implements Listener, FormAnswers {

    private final ScreenAnswers answers;
    private final Function<Player, Guest> guests;
    private final Scheduler scheduler;

    public ScreenClickListener(ScreenAnswers answers, Function<Player, Guest> guests, Scheduler scheduler) {
        this.answers = Objects.requireNonNull(answers, "answers");
        this.guests = Objects.requireNonNull(guests, "guests");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
    }

    @EventHandler
    public void onClick(PlayerCustomClickEvent event) {
        if (!PaperScreens.NAMESPACE.equals(event.getIdentifier().namespace())
                || !(event.getCommonConnection() instanceof PlayerGameConnection game)) {
            return;
        }
        answer(game.getPlayer(), event.getIdentifier().value(), answerOf(event.getDialogResponseView()));
    }

    @Override
    public void answer(Player player, String action, ScreenAnswers.Answer answer) {
        scheduler.entity(player, () -> {
            CompletableFuture<Void> unused = answers.answer(guests.apply(player), action, answer);
        });
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        answers.forget(event.getPlayer().getUniqueId());
    }

    static ScreenAnswers.Answer answerOf(@Nullable DialogResponseView view) {
        return new ScreenAnswers.Answer() {
            @Override
            public @Nullable String text(String key) {
                return view == null ? null : view.getText(key);
            }

            @Override
            public boolean ticked(String key) {
                return view != null && Boolean.TRUE.equals(view.getBoolean(key));
            }
        };
    }
}
