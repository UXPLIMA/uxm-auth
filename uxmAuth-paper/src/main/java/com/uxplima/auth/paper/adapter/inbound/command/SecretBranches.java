package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.uxplima.uxmlib.command.annotation.ConfiguredCommands;

public final class SecretBranches {

    static final List<String> BRANCHES = List.of("setpassword", "forceregister");

    private SecretBranches() {}

    public static Set<String> labels(ConfiguredCommands commands) {
        return words(Objects.requireNonNull(commands, "commands").entryOf(AdminCommand.KEY, AdminCommand.KEY));
    }

    public static Set<String> words(ConfiguredCommands commands) {
        Objects.requireNonNull(commands, "commands");
        Set<String> words = new LinkedHashSet<>();
        for (String branch : BRANCHES) {
            words.addAll(words(commands.entryOf(ConfiguredCommands.branchKey(AdminCommand.KEY, branch), branch)));
        }
        return Set.copyOf(words);
    }

    private static Set<String> words(ConfiguredCommands.Entry entry) {
        Set<String> words = new LinkedHashSet<>();
        words.add(entry.name().toLowerCase(Locale.ROOT));
        entry.aliases().forEach(alias -> words.add(alias.toLowerCase(Locale.ROOT)));
        entry.localizedAliases()
                .values()
                .forEach(each -> each.forEach(word -> words.add(word.toLowerCase(Locale.ROOT))));
        return Set.copyOf(words);
    }
}
