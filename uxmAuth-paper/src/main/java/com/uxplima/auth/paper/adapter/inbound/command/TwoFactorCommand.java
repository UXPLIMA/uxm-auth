package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

import org.bukkit.entity.Player;

import com.uxplima.auth.paper.adapter.inbound.factor.FactorLogin;
import com.uxplima.auth.paper.adapter.inbound.factor.FactorSetup;
import com.uxplima.auth.paper.adapter.inbound.factor.MailToggle;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.PlayerOnly;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;

@FromConfig(
        value = TwoFactorCommand.KEY,
        fallbackName = "2fa",
        description = "Ask for a code from an app after your password")
public final class TwoFactorCommand {

    public static final String KEY = "2fa";

    private static final String PERMISSION = "uxmauth.2fa";

    private final FactorSetup setup;
    private final FactorLogin login;
    private final MailToggle mail;

    public TwoFactorCommand(FactorSetup setup, FactorLogin login, MailToggle mail) {
        this.setup = Objects.requireNonNull(setup, "setup");
        this.login = Objects.requireNonNull(login, "login");
        this.mail = Objects.requireNonNull(mail, "mail");
    }

    @Subcommand("")
    @Permission(PERMISSION)
    @PlayerOnly
    public void code(Sender sender, @Arg(value = "code", optional = true) String code) {
        CompletableFuture<Void> unused = answer((Player) sender.bukkit(), code);
    }

    CompletableFuture<Void> answer(Player player, String code) {
        if (code.isBlank()) {
            setup.usage(player);
            return CompletableFuture.completedFuture(null);
        }
        return login.answer(player, code);
    }

    @FromConfig(value = "setup", fallbackName = "setup", description = "Show the key, the link and the QR code")
    @Permission(PERMISSION)
    @PlayerOnly
    public void start(Sender sender) {
        CompletableFuture<Void> unused = setup.setup((Player) sender.bukkit());
    }

    @FromConfig(
            value = "confirm",
            fallbackName = "confirm",
            description = "Turn it on with the first code from your app")
    @Permission(PERMISSION)
    @PlayerOnly
    public void confirm(Sender sender, @Arg(value = "code", optional = true) String code) {
        CompletableFuture<Void> unused = setup.confirm((Player) sender.bukkit(), code);
    }

    @FromConfig(value = "off", fallbackName = "off", description = "Turn it off with a code from your app")
    @Permission(PERMISSION)
    @PlayerOnly
    public void off(Sender sender, @Arg(value = "code", optional = true) String code) {
        CompletableFuture<Void> unused = setup.off((Player) sender.bukkit(), code);
    }

    @FromConfig(value = "backup", fallbackName = "backup", description = "Get new backup codes")
    @Permission(PERMISSION)
    @PlayerOnly
    public void backup(Sender sender, @Arg(value = "code", optional = true) String code) {
        CompletableFuture<Void> unused = setup.backup((Player) sender.bukkit(), code);
    }

    @FromConfig(value = "email-on", fallbackName = "email on", description = "Get your login code by email")
    @Permission(PERMISSION)
    @PlayerOnly
    public void mailOn(Sender sender) {
        CompletableFuture<Void> unused = mail.on((Player) sender.bukkit());
    }

    @FromConfig(value = "email-off", fallbackName = "email off", description = "Stop getting login codes by email")
    @Permission(PERMISSION)
    @PlayerOnly
    public void mailOff(Sender sender, @Arg(value = "code", optional = true) String code) {
        CompletableFuture<Void> unused = mail.off((Player) sender.bukkit(), code);
    }
}
