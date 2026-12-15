package com.uxplima.auth.paper.adapter.outbound.world;

import java.util.Objects;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import com.uxplima.auth.adapter.outbound.ScreenSettings;
import org.jspecify.annotations.Nullable;

public final class LoginWorld {

    private static final int FLOOR = 64;
    private static final double CENTRE = 0.5;

    private final Server server;
    private final Supplier<ScreenSettings> settings;
    private final Logger logger;
    private final Function<WorldCreator, @Nullable World> creator;

    public LoginWorld(Server server, Supplier<ScreenSettings> settings, Logger logger) {
        this(server, settings, logger, server::createWorld);
    }

    public LoginWorld(
            Server server,
            Supplier<ScreenSettings> settings,
            Logger logger,
            Function<WorldCreator, @Nullable World> creator) {
        this.server = Objects.requireNonNull(server, "server");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.creator = Objects.requireNonNull(creator, "creator");
    }

    public void prepare() {
        ScreenSettings now = settings.get();
        if (now.waitingRoom() != ScreenSettings.WaitingRoom.LOGIN_WORLD || server.getWorld(now.loginWorld()) != null) {
            return;
        }
        World made;
        try {
            made = creator.apply(new WorldCreator(now.loginWorld()).generator(new EmptyWorld()));
        } catch (UnsupportedOperationException cannot) {
            logger.warning("This server cannot make the login world " + now.loginWorld()
                    + " while it runs. Make it under that name, or players wait frozen where they joined.");
            return;
        }
        if (made != null) {
            made.getBlockAt(0, FLOOR, 0).setType(Material.BARRIER);
            made.setSpawnLocation(0, FLOOR + 1, 0);
        }
    }

    public Optional<Location> room() {
        ScreenSettings now = settings.get();
        if (now.waitingRoom() != ScreenSettings.WaitingRoom.LOGIN_WORLD) {
            return Optional.empty();
        }
        World world = server.getWorld(now.loginWorld());
        return Optional.ofNullable(world == null ? null : new Location(world, CENTRE, FLOOR + 1, CENTRE));
    }
}
