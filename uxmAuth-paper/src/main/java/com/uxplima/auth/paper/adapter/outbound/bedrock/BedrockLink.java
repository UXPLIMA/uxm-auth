package com.uxplima.auth.paper.adapter.outbound.bedrock;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import org.bukkit.Server;

public interface BedrockLink {

    record Player(boolean linked) {}

    BedrockLink NONE = new BedrockLink() {
        @Override
        public Optional<Player> player(UUID id) {
            return Optional.empty();
        }

        @Override
        public Optional<String> prefix() {
            return Optional.empty();
        }
    };

    Pattern JAVA_NAME = Pattern.compile("[A-Za-z0-9_]*");

    Optional<Player> player(UUID id);

    Optional<String> prefix();

    static BedrockLink on(Server server, Logger logger) {
        Objects.requireNonNull(server, "server");
        Objects.requireNonNull(logger, "logger");
        org.bukkit.plugin.Plugin floodgate = server.getPluginManager().getPlugin("floodgate");
        if (floodgate == null || !floodgate.isEnabled()) {
            return NONE;
        }
        return new FloodgateLink(floodgate.getClass().getClassLoader(), logger);
    }

    static java.util.function.Predicate<UUID> javaOnly(BedrockLink link, java.util.function.Predicate<UUID> clients) {
        Objects.requireNonNull(link, "link");
        Objects.requireNonNull(clients, "clients");
        return id -> link.player(id).isEmpty() && clients.test(id);
    }

    static boolean collides(String prefix) {
        return JAVA_NAME.matcher(Objects.requireNonNull(prefix, "prefix")).matches();
    }
}
