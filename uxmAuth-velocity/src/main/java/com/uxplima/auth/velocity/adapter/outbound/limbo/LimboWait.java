package com.uxplima.auth.velocity.adapter.outbound.limbo;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;

import net.kyori.adventure.text.Component;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.adapter.outbound.CaptchaImage;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.protection.CaptchaPicture;
import com.uxplima.auth.velocity.adapter.inbound.LimboVisit;
import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.proxy.Player;
import net.elytrium.limboapi.api.event.LoginLimboRegisterEvent;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;

public final class LimboWait {

    public interface Visits {
        LimboVisit visit(Player player, Waiter waiter, LimboVisit.Exit exit);
    }

    public record Waiter(UUID id, PlayerName name) {
        public Waiter {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(name, "name");
        }
    }

    private final LimboKit.Room room;
    private final Function<Player, Optional<Waiter>> waits;
    private final Visits visits;
    private final Supplier<AuthSettings.Timeouts> timeouts;
    private final AuthSettings.Spot spawn;
    private final BooleanSupplier still;
    private final Function<Player, Component> timeUp;
    private final Logger logger;

    public LimboWait(
            LimboKit.Room room,
            Function<Player, Optional<Waiter>> waits,
            Visits visits,
            Supplier<AuthSettings.Timeouts> timeouts,
            AuthSettings.Spot spawn,
            BooleanSupplier still,
            Function<Player, Component> timeUp,
            Logger logger) {
        this.room = Objects.requireNonNull(room, "room");
        this.waits = Objects.requireNonNull(waits, "waits");
        this.visits = Objects.requireNonNull(visits, "visits");
        this.timeouts = Objects.requireNonNull(timeouts, "timeouts");
        this.spawn = Objects.requireNonNull(spawn, "spawn");
        this.still = Objects.requireNonNull(still, "still");
        this.timeUp = Objects.requireNonNull(timeUp, "timeUp");
        this.logger = Objects.requireNonNull(logger, "logger");
    }

    @Subscribe
    public EventTask onRegister(LoginLimboRegisterEvent event) {
        return EventTask.async(() -> register(event));
    }

    void register(LoginLimboRegisterEvent event) {
        Player player = event.getPlayer();
        waits.apply(player)
                .ifPresent(waiter -> event.addOnJoinCallback(() -> room.spawn(player, new Stay(player, waiter))));
    }

    private final class Stay implements LimboKit.Guest {

        private final Player player;
        private final Waiter waiter;
        private LimboKit.@Nullable Inside standing;
        private final HeldSpot held = new HeldSpot(spawn);
        private @Nullable LimboVisit visit;
        private @Nullable ScheduledFuture<?> deadline;
        private @Nullable ScheduledFuture<?> reminders;

        Stay(Player player, Waiter waiter) {
            this.player = player;
            this.waiter = waiter;
        }

        @Override
        public void arrive(LimboKit.Inside inWorld) {
            standing = inWorld;
            inWorld.stopFalling();
            ScheduledExecutorService loop = inWorld.loop();
            LimboVisit made = visits.visit(player, waiter, new WorldExit(player, inWorld, loop));
            visit = made;
            made.arrive();
            AuthSettings.Timeouts limits = timeouts.get();
            long limit = (made.registered() ? limits.login() : limits.register()).toMillis();
            deadline = loop.schedule(() -> made.timeUp(timeUp.apply(player)), limit, TimeUnit.MILLISECONDS);
            long every = limits.reminder().toMillis();
            reminders = loop.scheduleAtFixedRate(made::remind, every, every, TimeUnit.MILLISECONDS);
        }

        @Override
        public void said(String line) {
            LimboVisit made = visit;
            if (made != null) {
                made.said(line).exceptionally(failure -> {
                    logger.warn("A line typed in the waiting world could not be answered.", failure);
                    return null;
                });
            }
        }

        @Override
        public void moved(double x, double y, double z) {
            LimboKit.Inside inWorld = standing;
            if (inWorld == null || !still.getAsBoolean() || !held.isLeftBy(x, y, z)) {
                return;
            }
            inWorld.stand(held.spot());
            inWorld.stopFalling();
        }

        @Override
        public void looked(float yaw, float pitch) {
            held.look(yaw, pitch);
        }

        @Override
        public void left() {
            standing = null;
            cancel(deadline);
            cancel(reminders);
            LimboVisit made = visit;
            if (made != null) {
                made.left();
            }
        }

        private void cancel(@Nullable ScheduledFuture<?> task) {
            if (task != null) {
                task.cancel(false);
            }
        }
    }

    private record WorldExit(Player player, LimboKit.Inside inWorld, ScheduledExecutorService loop)
            implements LimboVisit.Exit {

        @Override
        public void tell(Component text) {
            player.sendMessage(text);
        }

        @Override
        public void release() {
            loop.execute(inWorld::leave);
        }

        @Override
        public void sendAway(Component reason) {
            player.disconnect(reason);
        }

        @Override
        public void draw(CaptchaPicture picture) {
            inWorld.draw(CaptchaImage.of(picture));
        }
    }
}
