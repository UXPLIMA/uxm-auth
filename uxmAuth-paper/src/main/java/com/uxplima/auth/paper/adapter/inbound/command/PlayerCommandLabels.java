package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;

import org.bukkit.command.PluginIdentifiableCommand;
import org.bukkit.plugin.Plugin;

import com.uxplima.auth.paper.adapter.inbound.account.CrackedCommand;
import com.uxplima.auth.paper.adapter.inbound.account.UnregisterCommand;
import com.uxplima.uxmlib.command.annotation.ConfiguredCommands;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;

public final class PlayerCommandLabels {

    static final List<Class<?>> COMMANDS = List.of(
            LoginCommand.class,
            RegisterCommand.class,
            ChangePasswordCommand.class,
            LogoutCommand.class,
            ClaimCommand.class,
            CaptchaCommand.class,
            TwoFactorCommand.class,
            EmailCommand.class,
            RecoverCommand.class,
            UnregisterCommand.class,
            CrackedCommand.class);

    private PlayerCommandLabels() {}

    public static Set<String> of(ConfiguredCommands commands) {
        return labels(commands, false);
    }

    public static Set<String> enabled(ConfiguredCommands commands) {
        return labels(commands, true);
    }

    public static Predicate<String> ownedBy(Plugin plugin) {
        Objects.requireNonNull(plugin, "plugin");
        return label -> plugin.getServer().getCommandMap().getCommand(label) instanceof PluginIdentifiableCommand owned
                && owned.getPlugin() == plugin;
    }

    private static Set<String> labels(ConfiguredCommands commands, boolean onlyEnabled) {
        Objects.requireNonNull(commands, "commands");
        Set<String> labels = new LinkedHashSet<>();
        for (Class<?> command : COMMANDS) {
            FromConfig declared = Objects.requireNonNull(command.getAnnotation(FromConfig.class), command.getName());
            if (onlyEnabled && !commands.isEnabled(declared.value(), declared.fallbackName())) {
                continue;
            }
            ConfiguredCommands.Entry entry = commands.entryOf(declared.value(), declared.fallbackName());
            labels.add(entry.name().toLowerCase(Locale.ROOT));
            entry.aliases().forEach(alias -> labels.add(alias.toLowerCase(Locale.ROOT)));
            entry.localizedAliases()
                    .values()
                    .forEach(words -> words.forEach(word -> labels.add(word.toLowerCase(Locale.ROOT))));
        }
        return Set.copyOf(labels);
    }
}
