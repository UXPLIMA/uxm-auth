package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.Objects;
import java.util.function.Predicate;

import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.entity.Player;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.staff.StaffAction;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.Messages;

public final class StaffGate {

    private final Predicate<StaffAction> openInGame;
    private final Messages messages;

    public StaffGate(Predicate<StaffAction> openInGame, Messages messages) {
        this.openInGame = Objects.requireNonNull(openInGame, "openInGame");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    public boolean allows(CommandSender sender, StaffAction action) {
        Objects.requireNonNull(sender, "sender");
        Objects.requireNonNull(action, "action");
        if (sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender) {
            return true;
        }
        if (sender instanceof Player && openInGame.test(action)) {
            return true;
        }
        messages.send(sender, Keys.STAFF_CONSOLE_ONLY, Text.placeholder("command", action.key()));
        return false;
    }
}
