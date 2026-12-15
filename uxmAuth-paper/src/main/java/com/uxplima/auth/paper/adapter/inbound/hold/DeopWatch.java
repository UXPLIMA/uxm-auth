package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.bukkit.command.CommandSender;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.server.RemoteServerCommandEvent;
import org.bukkit.event.server.ServerCommandEvent;

import com.uxplima.auth.paper.adapter.outbound.hold.HoldKeeper;

public final class DeopWatch implements Listener {

    private static final String DEOP = "deop";
    private static final String PERMISSION = "minecraft.command.deop";

    private final HoldKeeper keeper;
    private final Function<String, Optional<UUID>> named;

    public DeopWatch(HoldKeeper keeper, Function<String, Optional<UUID>> named) {
        this.keeper = Objects.requireNonNull(keeper, "keeper");
        this.named = Objects.requireNonNull(named, "named");
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onConsole(ServerCommandEvent event) {
        heard(event.getSender(), event.getCommand());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onRemote(RemoteServerCommandEvent event) {
        heard(event.getSender(), event.getCommand());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayer(PlayerCommandPreprocessEvent event) {
        heard(event.getPlayer(), event.getMessage());
    }

    private void heard(CommandSender sender, String line) {
        String label = HoldListener.labelOf(line);
        if (!DEOP.equals(label.substring(label.indexOf(':') + 1)) || !sender.hasPermission(PERMISSION)) {
            return;
        }
        String[] words = line.strip().split("\\s+", 3);
        if (words.length < 2) {
            return;
        }
        String target = words[1];
        if (target.startsWith("@")) {
            keeper.withdrawEveryOp();
            return;
        }
        named.apply(target).ifPresent(keeper::withdrawOp);
    }
}
