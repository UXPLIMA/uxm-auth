package com.uxplima.auth.paper.adapter.outbound.hold;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import java.util.logging.Level;

import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.plugin.Plugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.uxmlib.scheduler.Scheduler;
import org.jspecify.annotations.Nullable;

public final class HoldKeeper {

    private static final float STILL = 0.0f;

    private static final GameMode HELD_MODE = GameMode.ADVENTURE;

    private final Plugin plugin;
    private final Scheduler scheduler;
    private final HeldStateStore store;
    private final Supplier<AuthSettings.Hold> hold;
    private final Predicate<Player> isHeld;
    private final Supplier<Optional<Location>> room;
    private final Passes passes;
    private final UnaryOperator<Location> safe;
    private final BiFunction<Player, Location, CompletableFuture<Boolean>> mover;
    private final Map<UUID, HeldState> taken = new ConcurrentHashMap<>();
    private final Map<UUID, Player> holders = new ConcurrentHashMap<>();
    private final Map<UUID, HeldState> emptied = new ConcurrentHashMap<>();

    private final Set<UUID> blinded = ConcurrentHashMap.newKeySet();
    private final Map<UUID, CompletableFuture<Void>> disk = new ConcurrentHashMap<>();
    private final Set<UUID> deopped = ConcurrentHashMap.newKeySet();

    private final Consumer<Player> unwritten;
    private final Predicate<ItemStack> ours;

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld) {
        this(plugin, scheduler, store, hold, isHeld, Optional::empty, new Passes());
    }

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld,
            Supplier<Optional<Location>> room,
            Passes passes) {
        this(plugin, scheduler, store, hold, isHeld, room, passes, Player::teleportAsync);
    }

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld,
            Supplier<Optional<Location>> room,
            Passes passes,
            BiFunction<Player, Location, CompletableFuture<Boolean>> mover) {
        this(plugin, scheduler, store, hold, isHeld, room, passes, mover, UnaryOperator.identity());
    }

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld,
            Supplier<Optional<Location>> room,
            Passes passes,
            BiFunction<Player, Location, CompletableFuture<Boolean>> mover,
            UnaryOperator<Location> safe) {
        this(plugin, scheduler, store, hold, isHeld, room, passes, mover, safe, Player::kick);
    }

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld,
            Supplier<Optional<Location>> room,
            Passes passes,
            BiFunction<Player, Location, CompletableFuture<Boolean>> mover,
            UnaryOperator<Location> safe,
            Consumer<Player> unwritten) {
        this(plugin, scheduler, store, hold, isHeld, room, passes, mover, safe, unwritten, item -> false);
    }

    public HoldKeeper(
            Plugin plugin,
            Scheduler scheduler,
            HeldStateStore store,
            Supplier<AuthSettings.Hold> hold,
            Predicate<Player> isHeld,
            Supplier<Optional<Location>> room,
            Passes passes,
            BiFunction<Player, Location, CompletableFuture<Boolean>> mover,
            UnaryOperator<Location> safe,
            Consumer<Player> unwritten,
            Predicate<ItemStack> ours) {
        this.ours = Objects.requireNonNull(ours, "ours");
        this.unwritten = Objects.requireNonNull(unwritten, "unwritten");
        this.safe = Objects.requireNonNull(safe, "safe");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.store = Objects.requireNonNull(store, "store");
        this.hold = Objects.requireNonNull(hold, "hold");
        this.isHeld = Objects.requireNonNull(isHeld, "isHeld");
        this.room = Objects.requireNonNull(room, "room");
        this.passes = Objects.requireNonNull(passes, "passes");
        this.mover = Objects.requireNonNull(mover, "mover");
    }

    public void arrive(Player player) {
        Objects.requireNonNull(player, "player");
        UUID id = player.getUniqueId();
        onDisk(id, () -> {
            Optional<HeldState> leftover = store.load(id);
            Optional<HeldPlace> left = store.loadPlace(id);
            scheduler.entity(player, () -> settle(player, leftover, left));
        });
    }

    public void giveBack(Player player) {
        Objects.requireNonNull(player, "player");
        scheduler.entity(player, () -> restore(player, false));
    }

    public void leave(Player player) {
        Objects.requireNonNull(player, "player");
        restore(player, true);
    }

    public void releaseAll() {
        for (Player player : plugin.getServer().getOnlinePlayers()) {
            UUID id = player.getUniqueId();
            if (!taken.containsKey(id)) {
                continue;
            }
            HeldPlace place = taken.get(id).place();
            try {
                restore(player, true);
                if (place != null) {
                    store.savePlace(id, place);
                }
                store.delete(id);
            } catch (RuntimeException | LinkageError failed) {
                plugin.getLogger()
                        .log(Level.WARNING, "Could not give " + player.getName() + " back what the hold kept", failed);
            }
        }
    }

    public boolean holds(Player player) {
        return taken.containsKey(Objects.requireNonNull(player, "player").getUniqueId());
    }

    public void withdrawOp(UUID player) {
        Objects.requireNonNull(player, "player");
        if (taken.containsKey(player)) {
            deopped.add(player);
        }
    }

    public void withdrawEveryOp() {
        deopped.addAll(taken.keySet());
    }

    private void settle(Player player, Optional<HeldState> leftover, Optional<HeldPlace> left) {
        UUID id = player.getUniqueId();
        if (!player.isOnline()) {
            return;
        }
        if (taken.containsKey(id)) {
            if (holders.get(id) == player) {
                if (isHeld.test(player)) {
                    hideTheWaitingFrom(player);
                }
                return;
            }
            forget(id);
        }
        leftover.ifPresent(state -> giveBackLeftover(player, state));
        hideTheWaitingFrom(player);
        if (!isHeld.test(player)) {
            left.flatMap(place -> place.on(plugin.getServer())).ifPresent(target -> move(player, target));
            if (leftover.isPresent() || left.isPresent()) {
                onDisk(id, () -> {
                    store.delete(id);
                    store.deletePlace(id);
                });
            }
            return;
        }
        HeldPlace place = room.get().isEmpty() ? null : placeOf(player, leftover, left);
        player.closeInventory();
        HeldState snapshot = capture(player, hold.get(), place);
        taken.put(id, snapshot);
        holders.put(id, player);
        strip(player, snapshot);
        player.updateCommands();
        onDisk(id, () -> {
            if (taken.get(id) != snapshot) {
                return;
            }
            try {
                store.save(id, snapshot);
            } catch (RuntimeException unwritable) {
                plugin.getLogger()
                        .log(
                                Level.WARNING,
                                "The held state of " + id + " could not be written, so the player is sent away",
                                unwritable);
                scheduler.entity(player, () -> {
                    if (player.isOnline() && taken.get(id) == snapshot) {
                        unwritten.accept(player);
                    }
                });
                return;
            }
            store.deletePlace(id);
        });
    }

    private void giveBackLeftover(Player player, HeldState state) {
        apply(player, state, true, Inventory.REPLACE);
        player.setGameMode(state.gameMode());
        if (state.op() && !player.isOp()) {
            plugin.getLogger()
                    .warning(player.getName() + " was an operator when the server stopped while they waited to log"
                            + " in. Operator status is not given back from the file; use /op if they should"
                            + " have it.");
        }
    }

    private void strip(Player player, HeldState snapshot) {
        UUID id = player.getUniqueId();
        if (!player.isOnline() || !isHeld.test(player) || taken.get(id) != snapshot) {
            return;
        }
        AuthSettings.Hold switches = hold.get();
        stripStats(player, switches);
        if (!snapshot.inventory().isEmpty()) {
            emptied.put(id, snapshot);
            player.getInventory().clear();
        }
        if (switches.blindness()) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false, false));
            blinded.add(player.getUniqueId());
        }
        if (switches.hidePlayers()) {
            for (Player other : plugin.getServer().getOnlinePlayers()) {
                if (!other.equals(player)) {
                    player.hidePlayer(plugin, other);
                    scheduler.entity(other, () -> other.hidePlayer(plugin, player));
                }
            }
        }
        room.get().ifPresent(target -> move(player, target));
    }

    private static void stripStats(Player player, AuthSettings.Hold switches) {
        if (switches.hideStats()) {
            player.setOp(false);
            player.setFlying(false);
            player.setAllowFlight(false);
            player.setWalkSpeed(STILL);
            player.setFlySpeed(STILL);
            player.setGameMode(HELD_MODE);
        }
        if (switches.movement()) {
            player.setFlying(false);
            player.setFlySpeed(STILL);
            player.setAllowFlight(true);
        }
    }

    private void restore(Player player, boolean leaving) {
        UUID id = player.getUniqueId();
        HeldState state = taken.remove(id);
        holders.remove(id);
        HeldState emptiedFor = emptied.remove(id);
        boolean withdrawn = deopped.remove(id);
        if (state != null) {
            apply(player, state, !leaving, emptiedFor == state ? Inventory.ON_TOP : Inventory.UNTOUCHED);
            giveBackStanding(player, state, withdrawn);
        }
        if (blinded.remove(id)) {
            player.removePotionEffect(PotionEffectType.BLINDNESS);
        }
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (!other.equals(player) && !isHeld.test(other)) {
                player.showPlayer(plugin, other);
                scheduler.entity(other, () -> other.showPlayer(plugin, player));
            }
        }
        if (!leaving) {
            player.updateCommands();
        }
        HeldPlace place = state == null ? null : state.place();
        if (leaving && place != null) {
            onDisk(id, () -> {
                store.savePlace(id, place);
                store.delete(id);
            });
        } else {
            onDisk(id, () -> store.delete(id));
        }
    }

    private @Nullable HeldPlace placeOf(Player player, Optional<HeldState> leftover, Optional<HeldPlace> left) {
        HeldPlace before = leftover.isPresent() ? leftover.get().place() : null;
        if (before != null) {
            return before;
        }
        if (left.isPresent()) {
            return left.get();
        }
        Location here = player.getLocation();
        return here == null || here.getWorld() == null ? null : HeldPlace.of(safe.apply(here));
    }

    private void move(Player player, Location target) {
        UUID id = player.getUniqueId();
        passes.allow(id);
        CompletableFuture<Void> unused = mover.apply(player, target).handle((moved, failure) -> {
            passes.done(id);
            return null;
        });
    }

    private void onDisk(UUID id, Runnable work) {
        CompletableFuture<Void> gate = new CompletableFuture<>();
        CompletableFuture<Void> before = disk.put(id, gate);
        CompletableFuture<Void> unused = (before == null ? CompletableFuture.<Void>completedFuture(null) : before)
                .thenRunAsync(work, scheduler::async)
                .handle((done, failure) -> {
                    if (failure != null) {
                        plugin.getLogger()
                                .log(
                                        Level.WARNING,
                                        "The held state of " + id + " could not be read or written",
                                        failure);
                    }
                    disk.remove(id, gate);
                    gate.complete(null);
                    return null;
                });
    }

    private void hideTheWaitingFrom(Player newcomer) {
        if (!hold.get().hidePlayers()) {
            return;
        }
        for (Player other : plugin.getServer().getOnlinePlayers()) {
            if (!other.equals(newcomer) && isHeld.test(other)) {
                newcomer.hidePlayer(plugin, other);
                scheduler.entity(other, () -> other.hidePlayer(plugin, newcomer));
            }
        }
    }

    private static HeldState capture(Player player, AuthSettings.Hold switches, @Nullable HeldPlace place) {
        List<ItemStack> inventory = switches.hideInventory()
                ? Arrays.stream(player.getInventory().getContents())
                        .map(HoldKeeper::orEmpty)
                        .toList()
                : List.of();
        return new HeldState(
                player.isOp(),
                player.getAllowFlight(),
                player.isFlying(),
                player.getWalkSpeed(),
                player.getFlySpeed(),
                player.getHealth(),
                player.getFoodLevel(),
                player.getGameMode(),
                inventory,
                place);
    }

    private static void giveBackStanding(Player player, HeldState state, boolean withdrawn) {
        if (state.op() && !withdrawn) {
            player.setOp(true);
        }
        if (player.getGameMode() == HELD_MODE) {
            player.setGameMode(state.gameMode());
        }
    }

    private void forget(UUID id) {
        taken.remove(id);
        holders.remove(id);
        emptied.remove(id);
        deopped.remove(id);
    }

    private enum Inventory {
        ON_TOP,
        REPLACE,
        UNTOUCHED
    }

    private void apply(Player player, HeldState state, boolean moveBack, Inventory inventoryBack) {
        player.setAllowFlight(state.allowFlight());
        player.setFlying(state.allowFlight() && state.flying());
        player.setWalkSpeed(state.walkSpeed());
        player.setFlySpeed(state.flySpeed());
        player.setHealth(Math.min(state.health(), maxHealth(player)));
        player.setFoodLevel(state.food());
        if (inventoryBack == Inventory.ON_TOP) {
            PlayerInventory inventory = player.getInventory();
            List<ItemStack> arrived = Arrays.stream(inventory.getContents())
                    .map(HoldKeeper::orEmpty)
                    .filter(item -> !item.isEmpty() && !ours.test(item))
                    .map(ItemStack::clone)
                    .toList();
            inventory.setContents(state.inventory().toArray(ItemStack[]::new));
            give(player, arrived);
        } else if (inventoryBack == Inventory.REPLACE && !state.inventory().isEmpty()) {
            player.getInventory().setContents(state.inventory().toArray(ItemStack[]::new));
        }
        HeldPlace place = state.place();
        if (moveBack && place != null) {
            place.on(plugin.getServer()).ifPresent(target -> move(player, target));
        }
    }

    private void give(Player player, List<ItemStack> items) {
        for (ItemStack item : items) {
            for (ItemStack rest : player.getInventory().addItem(item).values()) {
                for (ItemStack last : player.getEnderChest().addItem(rest).values()) {
                    plugin.getLogger()
                            .warning("No room for " + last.getAmount() + " " + last.getType() + " given to "
                                    + player.getName() + " while held; dropped at their feet.");
                    player.getWorld().dropItemNaturally(player.getLocation(), last);
                }
            }
        }
    }

    private static double maxHealth(Player player) {
        AttributeInstance max = player.getAttribute(Attribute.MAX_HEALTH);
        return max == null ? 20.0 : max.getValue();
    }

    private static ItemStack orEmpty(@Nullable ItemStack item) {
        return item == null ? ItemStack.empty() : item;
    }
}
