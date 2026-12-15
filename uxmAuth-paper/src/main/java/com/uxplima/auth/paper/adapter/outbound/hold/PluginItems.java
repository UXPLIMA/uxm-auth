package com.uxplima.auth.paper.adapter.outbound.hold;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;

import org.bukkit.inventory.ItemStack;

public final class PluginItems implements Predicate<ItemStack> {

    private final List<Predicate<ItemStack>> kinds = new CopyOnWriteArrayList<>();

    public void add(Predicate<ItemStack> kind) {
        kinds.add(Objects.requireNonNull(kind, "kind"));
    }

    @Override
    public boolean test(ItemStack item) {
        Objects.requireNonNull(item, "item");
        for (Predicate<ItemStack> kind : kinds) {
            if (kind.test(item)) {
                return true;
            }
        }
        return false;
    }
}
