package com.uxplima.auth.paper.adapter.inbound.command;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;

import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.perf.Timings;
import com.uxplima.auth.application.staff.ResolveConflict;
import com.uxplima.auth.paper.adapter.inbound.staff.DatabaseActions;
import com.uxplima.auth.paper.adapter.inbound.staff.PerfView;
import com.uxplima.auth.paper.adapter.inbound.staff.Staff;
import com.uxplima.auth.paper.adapter.inbound.staff.StaffActions;
import com.uxplima.uxmlib.command.Sender;
import com.uxplima.uxmlib.command.annotation.PlayerNames;
import com.uxplima.uxmlib.command.annotation.SuggestUsing;
import com.uxplima.uxmlib.command.annotation.annotations.Arg;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.command.annotation.annotations.Permission;
import com.uxplima.uxmlib.command.annotation.annotations.PlayerOnly;
import com.uxplima.uxmlib.command.annotation.annotations.Subcommand;
import com.uxplima.uxmlib.health.HealthCheck;
import com.uxplima.uxmlib.health.HealthReport;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.language.LanguageChoices;
import com.uxplima.uxmlib.text.language.LanguageNames;
import com.uxplima.uxmlib.text.message.Messages;

@FromConfig(value = AdminCommand.KEY, fallbackName = "uxmauth", description = "Administer the plugin")
public final class AdminCommand {

    public static final String KEY = "uxmauth";

    private final PluginSettings settings;
    private final Messages messages;
    private final String version;

    private final Scheduler scheduler;
    private final Supplier<List<HealthCheck>> health;
    private final LanguageChoices choices;
    private final LanguageOfAnotherPlayer another;
    private final Staff staff;
    private final StaffActions actions;
    private final PerfView perf;
    private final DatabaseActions databases;

    public AdminCommand(
            PluginSettings settings,
            Messages messages,
            String version,
            Scheduler scheduler,
            Supplier<List<HealthCheck>> health,
            LanguageChoices choices) {
        this(settings, messages, version, scheduler, health, choices, Staff.NONE);
    }

    public AdminCommand(
            PluginSettings settings,
            Messages messages,
            String version,
            Scheduler scheduler,
            Supplier<List<HealthCheck>> health,
            LanguageChoices choices,
            Staff staff) {
        this(settings, messages, version, scheduler, health, choices, staff, StaffActions.NONE);
    }

    public AdminCommand(
            PluginSettings settings,
            Messages messages,
            String version,
            Scheduler scheduler,
            Supplier<List<HealthCheck>> health,
            LanguageChoices choices,
            Staff staff,
            StaffActions actions) {
        this(
                settings,
                messages,
                version,
                scheduler,
                health,
                choices,
                staff,
                actions,
                new PerfView(new Timings(System::nanoTime), messages));
    }

    public AdminCommand(
            PluginSettings settings,
            Messages messages,
            String version,
            Scheduler scheduler,
            Supplier<List<HealthCheck>> health,
            LanguageChoices choices,
            Staff staff,
            StaffActions actions,
            PerfView perf) {
        this(settings, messages, version, scheduler, health, choices, staff, actions, perf, DatabaseActions.NONE);
    }

    public AdminCommand(
            PluginSettings settings,
            Messages messages,
            String version,
            Scheduler scheduler,
            Supplier<List<HealthCheck>> health,
            LanguageChoices choices,
            Staff staff,
            StaffActions actions,
            PerfView perf,
            DatabaseActions databases) {
        this.databases = Objects.requireNonNull(databases, "databases");
        this.perf = Objects.requireNonNull(perf, "perf");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.version = Objects.requireNonNull(version, "version");
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.health = Objects.requireNonNull(health, "health");
        this.choices = Objects.requireNonNull(choices, "choices");
        this.staff = Objects.requireNonNull(staff, "staff");
        this.actions = Objects.requireNonNull(actions, "actions");
        this.another = new LanguageOfAnotherPlayer(
                messages, choices, () -> settings.current().language().forcedLocale());
    }

    @Subcommand("")
    @Permission("uxmauth.admin.version")
    public void root(Sender sender) {
        messages.send(sender.bukkit(), Keys.USAGE);
    }

    @FromConfig(value = "reload", fallbackName = "reload", description = "Read the configuration and the content again")
    @Permission("uxmauth.admin.reload")
    public void reload(Sender sender) {
        long startedAt = System.nanoTime();
        try {
            settings.reload();
        } catch (RuntimeException reloadFailed) {
            messages.send(sender.bukkit(), Keys.RELOAD_FAILED);
            throw reloadFailed;
        }
        long millis = (System.nanoTime() - startedAt) / 1_000_000L;
        messages.send(sender.bukkit(), Keys.RELOADED, Text.placeholder("ms", String.valueOf(millis)));
    }

    @FromConfig(value = "version", fallbackName = "version", description = "Read the version this server runs")
    @Permission("uxmauth.admin.version")
    public void version(Sender sender) {
        messages.send(sender.bukkit(), Keys.VERSION, Text.placeholder("version", version));
    }

    @FromConfig(
            value = "doctor",
            fallbackName = "doctor",
            description = "Say how this plugin is, in one line per thing that can be wrong")
    @Permission("uxmauth.admin.doctor")
    public void doctor(Sender sender) {
        messages.send(sender.bukkit(), Keys.DOCTOR_HEADER);
        scheduler.async(() -> say(sender, HealthReport.run(health.get())));
    }

    @FromConfig(value = "forcelogin", fallbackName = "forcelogin", description = "Let a waiting player in")
    @Permission("uxmauth.admin.forcelogin")
    public void forceLogin(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = actions.forceLogin(sender.bukkit(), player);
    }

    @FromConfig(value = "unban", fallbackName = "unban", description = "Lift the ban on an address")
    @Permission("uxmauth.admin.unban")
    public void unban(Sender sender, @Arg("address") String address) {
        CompletableFuture<Void> unused = actions.unban(sender.bukkit(), address);
    }

    @FromConfig(value = "unregister", fallbackName = "unregister", description = "Remove an account")
    @Permission("uxmauth.admin.unregister")
    public void unregister(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = actions.unregister(sender.bukkit(), player);
    }

    @FromConfig(value = "setpassword", fallbackName = "setpassword", description = "Set an account's password")
    @Permission("uxmauth.admin.setpassword")
    public void setPassword(
            Sender sender,
            @Arg("player") @SuggestUsing(PlayerNames.KEY) String player,
            @Arg("password") String password) {
        CompletableFuture<Void> unused = actions.setPassword(sender.bukkit(), player, password);
    }

    @FromConfig(value = "forceregister", fallbackName = "forceregister", description = "Make an account")
    @Permission("uxmauth.admin.forceregister")
    public void forceRegister(
            Sender sender,
            @Arg("player") @SuggestUsing(PlayerNames.KEY) String player,
            @Arg("password") String password) {
        CompletableFuture<Void> unused = actions.forceRegister(sender.bukkit(), player, password);
    }

    @FromConfig(value = "disable2fa", fallbackName = "disable2fa", description = "Turn off an account's second factor")
    @Permission("uxmauth.admin.disable2fa")
    public void disableFactor(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = actions.disableFactor(sender.bukkit(), player);
    }

    @FromConfig(value = "markpremium", fallbackName = "markpremium", description = "Turn an account premium")
    @Permission("uxmauth.admin.markpremium")
    public void markPremium(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = actions.markPremium(sender.bukkit(), player);
    }

    @FromConfig(value = "markcracked", fallbackName = "markcracked", description = "Turn an account cracked")
    @Permission("uxmauth.admin.markcracked")
    public void markCracked(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = actions.markCracked(sender.bukkit(), player);
    }

    @FromConfig(value = "resolve", fallbackName = "resolve", description = "Settle a name two players want")
    @Permission("uxmauth.admin.resolve")
    public void resolve(
            Sender sender,
            @Arg("player") @SuggestUsing(PlayerNames.KEY) String player,
            @Arg("side") ResolveConflict.Side side) {
        CompletableFuture<Void> unused = actions.resolve(sender.bukkit(), player, side);
    }

    @FromConfig(value = "info", fallbackName = "info", description = "Read what is known of an account")
    @Permission("uxmauth.admin.info")
    public void info(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = staff.info(sender.bukkit(), player);
    }

    @FromConfig(value = "history", fallbackName = "history", description = "Read the latest logins of an account")
    @Permission("uxmauth.admin.history")
    public void history(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String player) {
        CompletableFuture<Void> unused = staff.history(sender.bukkit(), player);
    }

    @FromConfig(
            value = "database-move",
            fallbackName = "database move",
            description = "Move the accounts to another database")
    @Permission("uxmauth.admin.database")
    public void moveDatabase(Sender sender) {
        CompletableFuture<Void> unused = databases.move(sender.bukkit());
    }

    @FromConfig(
            value = "uuidscheme",
            fallbackName = "uuidscheme",
            description = "Move the accounts to another UUID scheme")
    @Permission("uxmauth.admin.database")
    public void uuidScheme(Sender sender, @Arg("scheme") String scheme) {
        CompletableFuture<Void> unused = databases.scheme(sender.bukkit(), scheme);
    }

    @FromConfig(value = "perf", fallbackName = "perf", description = "Read the time spent on each kind of work")
    @Permission("uxmauth.admin.perf")
    public void perf(Sender sender) {
        perf.show(sender.bukkit());
    }

    private void say(Sender sender, HealthReport report) {
        for (HealthReport.Entry entry : report.entries()) {
            messages.send(
                    sender.bukkit(),
                    switch (entry.result().status()) {
                        case OK -> Keys.DOCTOR_OK;
                        case WARN -> Keys.DOCTOR_WARN;
                        case FAIL -> Keys.DOCTOR_FAIL;
                    },
                    Text.placeholder("check", entry.name()),
                    Text.placeholder("said", entry.result().message()));
        }
        messages.send(sender.bukkit(), report.hasFailure() ? Keys.DOCTOR_UNWELL : Keys.DOCTOR_WELL);
    }

    @FromConfig(
            value = "lang",
            fallbackName = "lang",
            description = "Say what language this player reads, and what else this server has")
    @Permission("uxmauth.language")
    @PlayerOnly
    public void language(Sender sender) {
        Player player = player(sender);
        messages.send(
                player,
                Keys.LANGUAGE_CURRENT,
                Text.placeholder("language", LanguageNames.of(messages.localeOf(player))));
        messages.send(player, Keys.LANGUAGE_CHOICES, Text.component("languages", available(player)));
    }

    @FromConfig(
            value = "lang-set",
            fallbackName = "lang set",
            description = "Read this plugin in one language, whatever the client is set to")
    @Permission("uxmauth.language")
    @PlayerOnly
    public void setLanguage(Sender sender, @Arg("language") @SuggestUsing(LanguageSuggestions.KEY) String language) {
        Player player = player(sender);
        if (refusedBecauseForced(player)) {
            return;
        }
        Optional<Locale> wanted = choices.parse(language);
        if (wanted.isEmpty()) {
            messages.send(
                    player,
                    Keys.LANGUAGE_UNKNOWN,
                    Text.placeholder("input", language),
                    Text.component("languages", available(player)));
            return;
        }
        Locale locale = wanted.get();
        if (locale.equals(messages.localeOf(player))) {
            messages.send(player, Keys.LANGUAGE_ALREADY, Text.placeholder("language", LanguageNames.of(locale)));
            return;
        }
        choices.choose(player.getUniqueId(), locale);
        messages.send(player, Keys.LANGUAGE_CHANGED, Text.placeholder("language", LanguageNames.of(locale)));
    }

    @FromConfig(
            value = "lang-reset",
            fallbackName = "lang reset",
            description = "Follow the client again, as a player who never chose anything does")
    @Permission("uxmauth.language")
    @PlayerOnly
    public void resetLanguage(Sender sender) {
        Player player = player(sender);
        if (refusedBecauseForced(player)) {
            return;
        }
        choices.reset(player.getUniqueId());
        messages.send(player, Keys.LANGUAGE_RESET);
    }

    @FromConfig(
            value = "lang-set-player",
            fallbackName = "lang set-player",
            description = "Set the language another player reads")
    @Permission("uxmauth.admin.language")
    public void setLanguageOf(
            Sender sender,
            @Arg("player") @SuggestUsing(PlayerNames.KEY) String name,
            @Arg("language") @SuggestUsing(LanguageSuggestions.KEY) String language) {
        another.set(sender.bukkit(), name, language);
    }

    @FromConfig(
            value = "lang-reset-player",
            fallbackName = "lang reset-player",
            description = "Clear the language another player chose")
    @Permission("uxmauth.admin.language")
    public void resetLanguageOf(Sender sender, @Arg("player") @SuggestUsing(PlayerNames.KEY) String name) {
        another.reset(sender.bukkit(), name);
    }

    private Component available(Player player) {
        Component separator = messages.render(player, Keys.LANGUAGE_SEPARATOR);
        return Component.join(
                JoinConfiguration.separator(separator),
                choices.available().stream()
                        .map(locale -> Component.text(LanguageNames.of(locale)))
                        .toList());
    }

    private boolean refusedBecauseForced(Player player) {
        Optional<Locale> forced = settings.current().language().forcedLocale();
        if (forced.isEmpty()) {
            return false;
        }
        messages.send(player, Keys.LANGUAGE_FORCED, Text.placeholder("language", LanguageNames.of(forced.get())));
        return true;
    }

    private Player player(Sender sender) {
        if (sender.bukkit() instanceof Player player) {
            return player;
        }
        throw new IllegalStateException(
                "a player-only command reached a " + sender.bukkit().getClass());
    }
}
