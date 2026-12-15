package com.uxplima.auth.paper.adapter.inbound.account;

import java.util.Objects;
import java.util.UUID;
import java.util.function.BiPredicate;
import java.util.function.Consumer;
import java.util.function.Function;

import org.bukkit.entity.Player;

import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.uxmlib.scheduler.Scheduler;
import org.jspecify.annotations.Nullable;

public final class LoginNotices {

    private LoginNotices() {}

    public record Reach(
            Function<PlayerName, @Nullable Player> online, Scheduler scheduler, BiPredicate<Player, UUID> loggedInAs) {
        public Reach {
            Objects.requireNonNull(online, "online");
            Objects.requireNonNull(scheduler, "scheduler");
            Objects.requireNonNull(loggedInAs, "loggedInAs");
        }

        public void tell(PlayerName name, UUID account, Consumer<Player> tell) {
            Player player = online.apply(Objects.requireNonNull(name, "name"));
            if (player == null) {
                return;
            }
            scheduler.entity(player, () -> {
                if (loggedInAs.test(player, account)) {
                    tell.accept(player);
                }
            });
        }
    }
}
