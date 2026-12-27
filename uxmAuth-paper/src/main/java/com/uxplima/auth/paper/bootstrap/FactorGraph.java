package com.uxplima.auth.paper.bootstrap;

import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;
import java.util.function.Predicate;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.adapter.outbound.SecretSeal;
import com.uxplima.auth.application.LogIn;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.factor.ConfirmFactor;
import com.uxplima.auth.application.factor.FactorCheck;
import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.factor.SetUpTotp;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.mail.MailFactor;
import com.uxplima.auth.application.mail.MailedLoginCode;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.network.NetworkSecret;
import com.uxplima.auth.paper.adapter.inbound.command.Replies;
import com.uxplima.auth.paper.adapter.inbound.command.TwoFactorCommand;
import com.uxplima.auth.paper.adapter.inbound.factor.BedrockSetupForm;
import com.uxplima.auth.paper.adapter.inbound.factor.FactorLogin;
import com.uxplima.auth.paper.adapter.inbound.factor.FactorSetup;
import com.uxplima.auth.paper.adapter.inbound.factor.MailToggle;
import com.uxplima.auth.paper.adapter.inbound.factor.OwedSetups;
import com.uxplima.auth.paper.adapter.inbound.factor.QrMapGuard;
import com.uxplima.auth.paper.adapter.inbound.factor.SetupDuty;
import com.uxplima.auth.paper.adapter.inbound.hold.MomentRunner;
import com.uxplima.auth.paper.adapter.inbound.screen.AuthScreens;
import com.uxplima.auth.paper.adapter.inbound.screen.FactorScreen;
import com.uxplima.auth.paper.adapter.inbound.screen.Guest;
import com.uxplima.auth.paper.adapter.inbound.screen.ScreenShower;
import com.uxplima.auth.paper.adapter.outbound.factor.QrMap;
import com.uxplima.auth.paper.adapter.outbound.hold.PluginItems;
import com.uxplima.auth.paper.adapter.outbound.network.NetworkMember;
import com.uxplima.uxmlib.bedrock.BedrockScreen;
import com.uxplima.uxmlib.storage.sql.Database;
import com.uxplima.uxmlib.text.message.Messages;

final class FactorGraph {

    static final String KEY_FILE = "second-factor.key";

    final SecondStep secondStep;
    final FactorScreen screen;
    final QrMapGuard guard;
    final SetupDuty duty;

    final Factors factors;

    final FactorCheck check;

    private final FactorSetup setup;
    private final MailToggle mailToggle;
    private final Sessions sessions;
    private final Messages messages;

    record Guards(LogIn.Failures failures, LogIn.Lockout lockout, LogIn.Captcha captcha) {}

    FactorGraph(
            Plugin plugin,
            PluginSettings settings,
            Database database,
            AccountRepository accounts,
            Sessions sessions,
            Guards guards,
            Predicate<UUID> bedrock,
            Hashing hashing,
            HashingLane lane,
            Replies replies,
            MomentRunner moments,
            Messages messages,
            AuthScreens screens,
            ScreenShower shower,
            MailGraph mail,
            Factors factors,
            PluginItems pluginItems) {
        this.sessions = sessions;
        this.messages = messages;
        LogIn.Failures failures = guards.failures();
        Path folder = plugin.getDataFolder().toPath();
        this.factors = factors;
        this.secondStep = new SecondStep(
                factors, mail.emails, () -> settings.current().secondFactor().step(), mail::loginMailed);
        this.check = new FactorCheck(
                factors,
                hashing,
                () -> settings.current().secondFactor().setup().totp(),
                () -> settings.current().secondFactor().setup().backup(),
                new MailedLoginCode(mail.emails, mail.codes));
        ConfirmFactor confirm = new ConfirmFactor(
                accounts, sessions, check, failures, guards.lockout(), guards.captcha(), Instant::now);
        this.screen = new FactorScreen(confirm, screens, shower, messages, lane);
        SetUpTotp setUp = new SetUpTotp(
                factors,
                check,
                () -> settings.current().secondFactor().setup(),
                failures,
                new SecureRandom(),
                Instant::now);
        Optional<QrMap> qr = QrMap.open(plugin.getServer(), folder.resolve("qr-map.id"), plugin.getLogger());
        qr.ifPresent(map -> pluginItems.add(map::holds));
        OwedSetups owed = new OwedSetups(sessions);
        this.setup = new FactorSetup(
                setUp,
                sessions,
                owed,
                () -> settings.current().secondFactor().setup(),
                qr.<FactorSetup.Hand>map(map -> map).orElse(FactorSetup.Hand.NONE),
                new BedrockSetupForm(BedrockScreen.forServer(plugin.getServer()), messages),
                bedrock,
                lane,
                replies,
                moments,
                messages);
        this.guard = new QrMapGuard(
                item -> qr.map(map -> map.holds(item)).orElse(false),
                player -> qr.ifPresent(map -> map.take(player)),
                setup::left);
        this.mailToggle = new MailToggle(
                new MailFactor(mail.emails, MailFactor.by(check, Instant::now), failures),
                sessions,
                lane,
                replies,
                moments,
                messages);
        this.duty = new SetupDuty(
                owed,
                () -> settings.current().secondFactor().requiredPermission(),
                id -> setUp.active(id) || mail.emails.mailsLoginCode(id),
                setup,
                bedrock,
                lane,
                replies,
                messages);
    }

    TwoFactorCommand command(Function<Player, Guest> guests) {
        return new TwoFactorCommand(setup, new FactorLogin(sessions, screen, guests, messages), mailToggle);
    }

    static SecretSeal seal(NetworkMember member, Path folder) {
        Path file = folder.resolve(KEY_FILE);
        Optional<NetworkSecret> secret = member.joined() ? member.secret() : Optional.empty();
        SecretSeal seal = secret.map(shared -> SecretSeal.fromPassphrase(shared.encoded()))
                .map(shared ->
                        SecretSeal.readKeyFile(file).map(shared::openingAlso).orElse(shared))
                .orElseGet(() -> SecretSeal.fromKeyFile(file, new SecureRandom()));
        return member.forwarded()
                .filter(forwarded -> !secret.equals(Optional.of(forwarded)))
                .map(forwarded -> seal.openingAlso(SecretSeal.fromPassphrase(forwarded.encoded())))
                .orElse(seal);
    }
}
