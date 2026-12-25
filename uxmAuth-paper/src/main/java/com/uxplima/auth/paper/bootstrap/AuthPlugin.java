package com.uxplima.auth.paper.bootstrap;

import java.util.logging.Level;

import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.plugin.java.JavaPlugin;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;

import net.kyori.adventure.text.Component;

import com.uxplima.auth.adapter.outbound.ImportFailed;
import com.uxplima.auth.adapter.outbound.SchemeChanged;
import com.uxplima.auth.paper.adapter.inbound.listener.LockedDoor;
import org.bstats.bukkit.Metrics;
import org.jspecify.annotations.Nullable;

public class AuthPlugin extends JavaPlugin {

    private static final int METRICS_ID = 36270;

    private @Nullable PluginModule module;

    @Override
    public void onEnable() {
        PluginModule wired = null;
        try {
            wired = new PluginModule(this);
            wired.wire();
        } catch (SchemeChanged | ImportFailed refused) {
            getLogger().severe(refused.getMessage());
            lock(wired);
            return;
        } catch (Throwable failed) {
            getLogger().log(Level.SEVERE, "uxmAuth could not start: " + failed.getMessage(), failed);
            lock(wired);
            return;
        }
        module = wired;
        try {
            startMetrics();
        } catch (RuntimeException uncounted) {
            getLogger().log(Level.WARNING, "The anonymous counts could not start", uncounted);
        }
    }

    @Override
    public void onDisable() {
        if (module != null) {
            module.shutdown();
            module = null;
        }
    }

    private void lock(@Nullable PluginModule wired) {
        try {
            if (wired != null) {
                wired.shutdown();
            }
        } catch (Throwable halfBuilt) {
            getLogger().log(Level.WARNING, "What the failed start had opened did not all close", halfBuilt);
        }
        try {
            HandlerList.unregisterAll(this);
        } catch (Throwable stuck) {
            getLogger().log(Level.WARNING, "The listeners of the failed start could not all be removed", stuck);
        }
        try {
            getServer().getPluginManager().registerEvents(new LockedDoor(), this);
        } catch (Throwable unregistered) {
            getLogger().log(Level.SEVERE, "The locked door could not be put up", unregistered);
        }
        sendEveryoneAway();
        getLogger().severe("Every login is refused until uxmAuth starts. Fix the cause above, then restart.");
    }

    private void sendEveryoneAway() {
        Component reason = LockedDoor.reason();
        try {
            for (Player online : getServer().getOnlinePlayers()) {
                ScheduledTask unused = online.getScheduler().run(this, task -> online.kick(reason), null);
            }
        } catch (Throwable unreached) {
            getLogger().log(Level.SEVERE, "The players online could not all be sent away", unreached);
        }
    }

    private void startMetrics() {
        if (METRICS_ID <= 0) {
            return;
        }
        new Metrics(this, METRICS_ID);
    }
}
