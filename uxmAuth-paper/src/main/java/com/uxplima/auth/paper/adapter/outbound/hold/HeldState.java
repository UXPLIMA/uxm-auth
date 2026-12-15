package com.uxplima.auth.paper.adapter.outbound.hold;

import java.util.List;
import java.util.Objects;

import org.bukkit.GameMode;
import org.bukkit.inventory.ItemStack;

import org.jspecify.annotations.Nullable;

public record HeldState(
        boolean op,
        boolean allowFlight,
        boolean flying,
        float walkSpeed,
        float flySpeed,
        double health,
        int food,
        GameMode gameMode,
        List<ItemStack> inventory,
        @Nullable HeldPlace place) {

    public HeldState {
        Objects.requireNonNull(gameMode, "gameMode");
        inventory = Objects.requireNonNull(inventory, "inventory").stream()
                .map(ItemStack::clone)
                .toList();
    }

    public HeldState(
            boolean op,
            boolean allowFlight,
            boolean flying,
            float walkSpeed,
            float flySpeed,
            double health,
            int food,
            GameMode gameMode,
            List<ItemStack> inventory) {
        this(op, allowFlight, flying, walkSpeed, flySpeed, health, food, gameMode, inventory, null);
    }

    public static HeldState empty(GameMode gameMode) {
        return new HeldState(false, false, false, 0.2f, 0.1f, 20.0, 20, gameMode, List.of());
    }
}
