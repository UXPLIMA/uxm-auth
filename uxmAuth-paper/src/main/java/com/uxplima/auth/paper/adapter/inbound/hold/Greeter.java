package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.Predicate;

import org.bukkit.entity.Player;

import com.uxplima.auth.adapter.outbound.AuthSettings;

public final class Greeter {

    private final MomentRunner moments;
    private final BiConsumer<Player, Runnable> later;
    private final Predicate<Player> stillWaiting;
    private final Map<UUID, Pending> waiting = new ConcurrentHashMap<>();

    private record Pending(AuthSettings.Moment moment, boolean welcome) {}

    public Greeter(MomentRunner moments, BiConsumer<Player, Runnable> later, Predicate<Player> stillWaiting) {
        this.moments = Objects.requireNonNull(moments, "moments");
        this.later = Objects.requireNonNull(later, "later");
        this.stillWaiting = Objects.requireNonNull(stillWaiting, "stillWaiting");
    }

    public void greet(Player player, AuthSettings.Moment moment) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(moment, "moment");
        waiting.put(player.getUniqueId(), new Pending(moment, false));
        later.accept(player, () -> flush(player));
    }

    public void welcome(Player player, AuthSettings.Moment moment) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(moment, "moment");
        waiting.put(player.getUniqueId(), new Pending(moment, true));
        later.accept(player, () -> flush(player));
    }

    public void languageKnown(Player player) {
        flush(Objects.requireNonNull(player, "player"));
    }

    public void forget(Player player) {
        waiting.remove(Objects.requireNonNull(player, "player").getUniqueId());
    }

    private void flush(Player player) {
        Pending pending = waiting.remove(player.getUniqueId());
        if (pending != null && player.isOnline() && stillWaiting.test(player) != pending.welcome()) {
            moments.fire(player, pending.moment());
        }
    }
}
