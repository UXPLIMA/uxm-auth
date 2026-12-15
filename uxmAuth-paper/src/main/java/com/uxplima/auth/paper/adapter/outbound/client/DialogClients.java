package com.uxplima.auth.paper.adapter.outbound.client;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import java.util.logging.Level;
import java.util.logging.Logger;

import org.bukkit.Server;
import org.bukkit.plugin.Plugin;

public final class DialogClients implements Predicate<UUID> {

    public static final int UNKNOWN = -1;

    static final int FIRST_WITH_DIALOGS = 771;

    private static final String VIA_PLUGIN = "ViaVersion";
    private static final String VIA_API = "com.viaversion.viaversion.api.Via";

    private final ToIntFunction<UUID> versions;

    DialogClients(ToIntFunction<UUID> versions) {
        this.versions = Objects.requireNonNull(versions, "versions");
    }

    public static Predicate<UUID> on(Server server, Logger logger) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(logger, "logger");
        Plugin via = server.getPluginManager().getPlugin(VIA_PLUGIN);
        if (via == null || !via.isEnabled()) {
            return id -> true;
        }
        return new DialogClients(new ViaVersions(via.getClass().getClassLoader(), logger));
    }

    @Override
    public boolean test(UUID connection) {
        int version = versions.applyAsInt(Objects.requireNonNull(connection, "connection"));
        return version == UNKNOWN || version >= FIRST_WITH_DIALOGS;
    }

    private static final class ViaVersions implements ToIntFunction<UUID> {

        private final ClassLoader loader;
        private final Logger logger;

        ViaVersions(ClassLoader loader, Logger logger) {
            this.loader = loader;
            this.logger = logger;
        }

        @Override
        public int applyAsInt(UUID connection) {
            try {
                Object api =
                        Class.forName(VIA_API, true, loader).getMethod("getAPI").invoke(null);
                Method version = api.getClass().getMethod("getPlayerVersion", UUID.class);
                return version.invoke(api, connection) instanceof Integer number ? number : UNKNOWN;
            } catch (ReflectiveOperationException | RuntimeException failed) {
                Throwable cause = failed instanceof InvocationTargetException wrapped && wrapped.getCause() != null
                        ? wrapped.getCause()
                        : failed;
                logger.log(Level.FINE, "ViaVersion could not tell a client's version", cause);
                return UNKNOWN;
            }
        }
    }
}
