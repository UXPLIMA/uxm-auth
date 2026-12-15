package com.uxplima.auth.adapter.outbound;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.uxplima.uxmlib.config.HoconConfig;
import org.spongepowered.configurate.ConfigurationNode;
import org.spongepowered.configurate.serialize.SerializationException;

public final class CommandFile {

    private CommandFile() {}

    public static boolean bringUpToDate(Path file, ClassLoader resources) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(resources, "resources");
        if (!Files.isRegularFile(file)) {
            return false;
        }
        return HoconConfig.load(file).mergeDefaults("commands.conf", resources);
    }

    public static Set<String> labels(Path file, String key) {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(key, "key");
        ConfigurationNode command = HoconConfig.load(file).nodeAt("commands", key);
        Set<String> labels = new LinkedHashSet<>();
        if (command.virtual() || !command.node("enabled").getBoolean(true)) {
            return labels;
        }
        add(labels, command.node("name").getString(key));
        try {
            for (String alias : command.node("aliases").getList(String.class, java.util.List.of())) {
                add(labels, alias);
            }
            for (ConfigurationNode language :
                    command.node("localized-aliases").childrenMap().values()) {
                for (String word : language.getList(String.class, java.util.List.of())) {
                    add(labels, word);
                }
            }
        } catch (SerializationException unreadable) {
            throw new IllegalArgumentException(
                    "commands." + key + " holds a list that is not a list of words: " + unreadable.getMessage(),
                    unreadable);
        }
        return labels;
    }

    private static void add(Set<String> labels, String word) {
        String clean = word.trim().toLowerCase(Locale.ROOT);
        if (!clean.isEmpty()) {
            labels.add(clean);
        }
    }
}
