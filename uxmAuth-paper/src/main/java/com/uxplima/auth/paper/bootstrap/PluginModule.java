package com.uxplima.auth.paper.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.ServicesManager;
import org.bukkit.plugin.java.JavaPlugin;

import com.uxplima.auth.adapter.outbound.AuthDatabase;
import com.uxplima.auth.adapter.outbound.CommandFile;
import com.uxplima.auth.adapter.outbound.PluginHealth;
import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.adapter.outbound.RecordedScheme;
import com.uxplima.auth.adapter.outbound.ScreenFile;
import com.uxplima.auth.adapter.outbound.mail.MailFiles;
import com.uxplima.auth.api.AuthApi;
import com.uxplima.auth.api.AuthApiProvider;
import com.uxplima.auth.application.SessionsAuthApi;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.paper.adapter.inbound.account.CrackedCommand;
import com.uxplima.auth.paper.adapter.inbound.account.UnregisterCommand;
import com.uxplima.auth.paper.adapter.inbound.command.AdminCommand;
import com.uxplima.auth.paper.adapter.inbound.command.CaptchaCommand;
import com.uxplima.auth.paper.adapter.inbound.command.ChangePasswordCommand;
import com.uxplima.auth.paper.adapter.inbound.command.ClaimCommand;
import com.uxplima.auth.paper.adapter.inbound.command.EmailCommand;
import com.uxplima.auth.paper.adapter.inbound.command.LanguageSuggestions;
import com.uxplima.auth.paper.adapter.inbound.command.LoginCommand;
import com.uxplima.auth.paper.adapter.inbound.command.LogoutCommand;
import com.uxplima.auth.paper.adapter.inbound.command.PremiumCommand;
import com.uxplima.auth.paper.adapter.inbound.command.RecoverCommand;
import com.uxplima.auth.paper.adapter.inbound.command.RegisterCommand;
import com.uxplima.auth.paper.adapter.inbound.command.SessionCommand;
import com.uxplima.auth.paper.adapter.inbound.command.TwoFactorCommand;
import com.uxplima.auth.paper.adapter.inbound.listener.LanguageListener;
import com.uxplima.auth.paper.adapter.inbound.placeholder.AuthPlaceholders;
import com.uxplima.auth.paper.adapter.inbound.screen.ConnectingLocales;
import com.uxplima.auth.paper.adapter.inbound.staff.DatabaseActions;
import com.uxplima.auth.paper.adapter.inbound.staff.PerfView;
import com.uxplima.auth.paper.adapter.inbound.staff.Staff;
import com.uxplima.auth.paper.adapter.inbound.staff.StaffActions;
import com.uxplima.auth.paper.adapter.outbound.network.NetworkHealth;
import com.uxplima.auth.paper.adapter.outbound.network.NetworkMember;
import com.uxplima.uxmlib.command.annotation.AnnotatedCommands;
import com.uxplima.uxmlib.command.annotation.CommandMessages;
import com.uxplima.uxmlib.command.annotation.ConfiguredCommands;
import com.uxplima.uxmlib.command.annotation.ParamResolvers;
import com.uxplima.uxmlib.command.annotation.annotations.FromConfig;
import com.uxplima.uxmlib.config.FeatureFiles;
import com.uxplima.uxmlib.hook.placeholder.PlaceholderExpansions;
import com.uxplima.uxmlib.hook.placeholder.PlaceholderRegistry;
import com.uxplima.uxmlib.scheduler.PaperScheduler;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.scheduler.TaskHandle;
import com.uxplima.uxmlib.storage.sql.Database;
import com.uxplima.uxmlib.text.language.FilePlayerLanguages;
import com.uxplima.uxmlib.text.language.LanguageChoices;
import com.uxplima.uxmlib.text.language.LanguageFileUpdates;
import com.uxplima.uxmlib.text.language.LanguageResolver;
import com.uxplima.uxmlib.text.language.LanguageServices;
import com.uxplima.uxmlib.text.language.Languages;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;
import com.uxplima.uxmlib.text.style.Theme;
import com.uxplima.uxmlib.text.style.ThemeFiles;
import org.jspecify.annotations.Nullable;
import org.spongepowered.configurate.ConfigurateException;

final class PluginModule {

    private static final String MESSAGES = "messages";

    private static final String THEME_FOLDER = "uxmTheme";

    private static final Duration SAVE_PERIOD = Duration.ofMinutes(5);

    private final JavaPlugin plugin;
    private final PluginSettings settings;
    private final NetworkMember member;
    private final ScreenFile screens;

    private @Nullable Styler styler;

    private @Nullable Messages messages;

    private volatile Languages languages;

    private @Nullable FilePlayerLanguages store;

    private @Nullable TaskHandle saveTask;

    private @Nullable Database database;

    private @Nullable AuthGraph auth;
    private @Nullable Runnable unpublish;
    private @Nullable Runnable withdraw;

    PluginModule(JavaPlugin plugin) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        Path dataFolder = plugin.getDataFolder().toPath();
        extractDefaults(dataFolder);
        this.settings = new PluginSettings(dataFolder.resolve("config.conf"));
        this.member = NetworkMember.of(() -> settings.current().network(), plugin.getLogger());
        this.screens = new ScreenFile(dataFolder.resolve("screens.conf"));
        this.languages = readLanguages();
    }

    void wire() {
        Scheduler scheduler = new PaperScheduler(plugin);
        reportProblems();
        member.start();
        this.database = openDatabase();

        FilePlayerLanguages chosen =
                FilePlayerLanguages.loadedFrom(plugin.getDataFolder().toPath().resolve("languages.conf"));
        this.store = chosen;

        LanguageResolver resolver =
                new LanguageResolver(() -> settings.current().language(), chosen, LanguageServices::registered);

        Messages messages = new Messages(
                styledCatalog(),
                new ConnectingLocales(
                        resolver, () -> settings.current().language(), chosen, LanguageServices::registered));
        this.messages = messages;
        settings.afterReload(this::reload);

        LanguageChoices choices = new LanguageChoices(
                this::foundLocales, resolver, settings.current().language());

        plugin.getServer().getPluginManager().registerEvents(new LanguageListener(resolver), plugin);
        this.saveTask = scheduler.asyncTimer(SAVE_PERIOD, SAVE_PERIOD, handle -> saveChoices());

        registerCommands(scheduler, messages, choices);
    }

    private java.util.List<com.uxplima.uxmlib.health.HealthCheck> healthChecks() {
        return java.util.List.of(
                PluginHealth.languages(() -> foundLocales().size()),
                PluginHealth.storage(() -> {
                    Database open = database;
                    return open != null && open.ping();
                }),
                PluginHealth.windows(() -> {
                    AuthGraph graph = auth;
                    return graph == null ? 0 : graph.staffing.windowsRead();
                }),
                PluginHealth.placeholders(() -> unpublish != null),
                PluginHealth.websiteHash(() -> settings.current().websiteTable()),
                NetworkHealth.of(member));
    }

    void shutdown() {
        if (saveTask != null) {
            saveTask.cancel();
            saveTask = null;
        }
        saveChoices();
        store = null;
        if (withdraw != null) {
            withdraw.run();
            withdraw = null;
        }
        if (unpublish != null) {
            unpublish.run();
            unpublish = null;
        }
        if (auth != null) {
            auth.close();
            auth = null;
        }
        if (database != null) {
            database.close();
            database = null;
        }
    }

    private void offerApi(AuthGraph graph) {
        AuthApi api = new SessionsAuthApi(graph.sessions::state);
        ServicesManager services = plugin.getServer().getServicesManager();
        services.register(AuthApi.class, api, plugin, ServicePriority.Normal);
        Runnable fromProvider = AuthApiProvider.offer(api);
        this.withdraw = () -> {
            fromProvider.run();
            services.unregister(AuthApi.class, api);
        };
    }

    private void publishPlaceholders(AuthGraph graph) {
        this.unpublish = PlaceholderExpansions.registered(
                        AuthPlaceholders.IDENTIFIER,
                        new PlaceholderRegistry()
                                .fallback(new AuthPlaceholders(
                                        graph.sessions::state,
                                        graph.factorStates,
                                        () -> settings.current()
                                                .placeholders()
                                                .dates()
                                                .withZone(ZoneId.systemDefault()))),
                        "UXPLIMA",
                        plugin.getPluginMeta().getVersion())
                .orElse(null);
    }

    private Database openDatabase() {
        Database opened = AuthDatabase.open(settings.current().storage(), plugin.getName());
        try {
            new RecordedScheme(opened).check(settings.current().ownership().uuidScheme());
            ImportGraph.run(plugin, settings, member, opened);
        } catch (RuntimeException refused) {
            opened.close();
            throw refused;
        }
        return opened;
    }

    private void saveChoices() {
        FilePlayerLanguages open = store;
        if (open == null || !open.dirty()) {
            return;
        }
        try {
            open.save();
        } catch (RuntimeException unwritable) {
            plugin.getSLF4JLogger().warn("Cannot write the language store.", unwritable);
        }
    }

    private void registerCommands(Scheduler scheduler, Messages messages, LanguageChoices choices) {
        ConfiguredCommands commands =
                ConfiguredCommands.load(plugin.getDataFolder().toPath().resolve("commands.conf"));
        ParamResolvers resolvers = ParamResolvers.withDefaults()
                .messages(CommandMessages.fromCatalogue(messages))
                .replacer(FromConfig.class, commands.replacer())
                .suggestions(LanguageSuggestions.KEY, new LanguageSuggestions(choices));

        AuthGraph graph = new AuthGraph(
                plugin,
                scheduler,
                settings,
                member,
                screens,
                Objects.requireNonNull(database, "database"),
                messages,
                styler(),
                commands);
        this.auth = graph;
        graph.start();
        publishPlaceholders(graph);
        offerApi(graph);
        registerPlayerCommands(graph, commands, resolvers, scheduler);

        registerAdminCommand(
                commands,
                resolvers,
                scheduler,
                messages,
                choices,
                graph.staff,
                graph.desk,
                new PerfView(graph.timings, messages),
                graph.databases);
    }

    private void registerAdminCommand(
            ConfiguredCommands commands,
            ParamResolvers resolvers,
            Scheduler scheduler,
            Messages messages,
            LanguageChoices choices,
            Staff staff,
            StaffActions actions,
            PerfView perf,
            DatabaseActions databases) {
        if (commands.isEnabled(AdminCommand.KEY, "uxmauth")) {
            AnnotatedCommands.register(
                    plugin,
                    new AdminCommand(
                            settings,
                            messages,
                            plugin.getPluginMeta().getVersion(),
                            scheduler,
                            this::healthChecks,
                            choices,
                            staff,
                            actions,
                            perf,
                            databases),
                    resolvers,
                    scheduler);
        }
    }

    private void registerPlayerCommands(
            AuthGraph graph, ConfiguredCommands commands, ParamResolvers resolvers, Scheduler scheduler) {
        registerIfEnabled(commands, LoginCommand.KEY, "login", graph.login, resolvers, scheduler);
        registerIfEnabled(commands, RegisterCommand.KEY, "register", graph.register, resolvers, scheduler);
        registerIfEnabled(
                commands, ChangePasswordCommand.KEY, "changepassword", graph.changePassword, resolvers, scheduler);
        registerIfEnabled(commands, LogoutCommand.KEY, "logout", graph.logout, resolvers, scheduler);
        registerIfEnabled(commands, ClaimCommand.KEY, "claim", graph.claim, resolvers, scheduler);
        registerIfEnabled(commands, PremiumCommand.KEY, "premium", graph.premium, resolvers, scheduler);
        registerIfEnabled(commands, UnregisterCommand.KEY, "unregister", graph.unregister, resolvers, scheduler);
        registerIfEnabled(commands, CrackedCommand.KEY, "cracked", graph.cracked, resolvers, scheduler);
        registerIfEnabled(commands, SessionCommand.KEY, "session", graph.session, resolvers, scheduler);
        registerIfEnabled(commands, CaptchaCommand.KEY, "captcha", graph.captchaCommand, resolvers, scheduler);
        registerIfEnabled(commands, TwoFactorCommand.KEY, "2fa", graph.twoFactor, resolvers, scheduler);
        registerIfEnabled(commands, EmailCommand.KEY, "email", graph.email, resolvers, scheduler);
        registerIfEnabled(commands, RecoverCommand.KEY, "recover", graph.recover, resolvers, scheduler);
    }

    private void registerIfEnabled(
            ConfiguredCommands commands,
            String key,
            String fallbackName,
            Object handler,
            ParamResolvers resolvers,
            Scheduler scheduler) {
        if (commands.isEnabled(key, fallbackName)) {
            AnnotatedCommands.register(plugin, handler, resolvers, scheduler);
        }
    }

    private Set<Locale> foundLocales() {
        return languages.locales();
    }

    private Languages readLanguages() {
        return languagesIn(
                plugin.getDataFolder().toPath().resolve(MESSAGES),
                settings.current().defaultLocale(),
                getClass().getClassLoader());
    }

    static Languages languagesIn(Path folder, Locale defaultLocale, ClassLoader resources) {
        return Languages.load(folder, defaultLocale, resources, MESSAGES);
    }

    private void reportProblems() {
        for (String problem : languages.problems()) {
            plugin.getSLF4JLogger().warn(problem);
        }
        settings.current().protection().problems().forEach(plugin.getSLF4JLogger()::warn);
    }

    private Styler styler() {
        if (styler == null) {
            styler = new Styler(loadTheme());
        }
        return styler;
    }

    private Theme loadTheme() {
        Path dataFolder = plugin.getDataFolder().toPath();
        try {
            return ThemeFiles.load(ThemeFiles.shared(dataFolder, THEME_FOLDER), ThemeFiles.own(dataFolder));
        } catch (ConfigurateException | IllegalArgumentException unreadableTheme) {
            plugin.getSLF4JLogger().warn("Cannot read theme.conf. The shipped palette is used.", unreadableTheme);
            return Theme.defaults();
        }
    }

    private MessageCatalog styledCatalog() {
        Map<Locale, Map<String, String>> entries = languages.entries();
        return styler().style(
                        languages.catalog(),
                        List.of(Keys.values()),
                        entries,
                        settings.current().defaultLocale());
    }

    private void reload() {
        if (messages == null) {
            return;
        }
        this.languages = readLanguages();
        reportProblems();
        screens.reload();
        styler().reload(loadTheme());
        messages.reload(styledCatalog());
        AuthGraph graph = auth;
        if (graph != null) {
            graph.staffing.readWindows();
            graph.prepareLoginWorld();
        }
    }

    private void mergeShippedConfig(Path dataFolder) {
        Path file = dataFolder.resolve("config.conf");
        if (!Files.isRegularFile(file)) {
            return;
        }
        try {
            if (PluginSettings.bringUpToDate(file, getClass().getClassLoader())) {
                plugin.getSLF4JLogger()
                        .info("config.conf has the keys this release adds. Nothing you wrote changed, and the"
                                + " file as it was is in backups/.");
            }
        } catch (RuntimeException unreadable) {
            plugin.getSLF4JLogger().warn("config.conf could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void mergeShippedScreens(Path dataFolder) {
        Path file = dataFolder.resolve("screens.conf");
        try {
            if (ScreenFile.bringUpToDate(file, getClass().getClassLoader())) {
                plugin.getSLF4JLogger()
                        .info("screens.conf has the keys this release adds. Nothing you wrote changed, and the"
                                + " file as it was is in backups/.");
            }
        } catch (RuntimeException unreadable) {
            plugin.getSLF4JLogger().warn("screens.conf could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void mergeShippedCommands(Path dataFolder) {
        try {
            if (CommandFile.bringUpToDate(
                    dataFolder.resolve("commands.conf"), getClass().getClassLoader())) {
                plugin.getSLF4JLogger()
                        .info("commands.conf has the commands this release adds. Nothing you wrote changed, and the"
                                + " file as it was is in backups/.");
            }
        } catch (RuntimeException unreadable) {
            plugin.getSLF4JLogger().warn("commands.conf could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void splitFeatureFiles(Path dataFolder) {
        try {
            List<String> moved = FeatureFiles.moveOut(dataFolder.resolve("config.conf"), PluginSettings.FEATURE_FILES);
            if (!moved.isEmpty()) {
                plugin.getSLF4JLogger()
                        .info("Moved these settings out of config.conf into their own files: {}.", moved);
            }
            for (String block : PluginSettings.FEATURE_FILES) {
                saveIfAbsent(dataFolder, FeatureFiles.file(block));
            }
            List<String> added = PluginSettings.bringFeatureFilesUpToDate(
                    dataFolder, getClass().getClassLoader());
            if (!added.isEmpty()) {
                plugin.getSLF4JLogger()
                        .info(
                                "{} have the keys this release adds. Nothing you wrote changed, and each file as it"
                                        + " was is in backups/.",
                                added);
            }
        } catch (RuntimeException unreadable) {
            plugin.getSLF4JLogger()
                    .warn("The feature files could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void extractDefaults(Path dataFolder) {
        saveIfAbsent(dataFolder, "config.conf");
        mergeShippedConfig(dataFolder);
        splitFeatureFiles(dataFolder);
        saveIfAbsent(dataFolder, "screens.conf");
        mergeShippedScreens(dataFolder);
        saveIfAbsent(dataFolder, "commands.conf");
        mergeShippedCommands(dataFolder);
        saveIfAbsent(dataFolder, "passwords/common.txt");
        saveIfAbsent(dataFolder, "menus/info.conf");
        saveSharedTheme(dataFolder);
        reportCorrectedLines(
                LanguageFileUpdates.bringUpToDate(getClass().getClassLoader(), MESSAGES, dataFolder.resolve(MESSAGES)));
        MailFiles.extractShipped(getClass().getClassLoader(), dataFolder.resolve(MailFiles.FOLDER));
    }

    private void saveSharedTheme(Path dataFolder) {
        Path shared = ThemeFiles.shared(dataFolder, THEME_FOLDER);
        if (Files.isRegularFile(shared)) {
            return;
        }
        try (InputStream shipped = plugin.getResource("theme.conf")) {
            if (shipped == null) {
                return;
            }
            Path folder = shared.getParent();
            if (folder != null) {
                Files.createDirectories(folder);
            }
            Files.copy(shipped, shared);
        } catch (IOException unwritable) {
            plugin.getSLF4JLogger()
                    .warn("Cannot write the theme to {}. The shipped palette is used.", shared, unwritable);
        }
    }

    private void saveIfAbsent(Path dataFolder, String resource) {
        if (Files.isRegularFile(dataFolder.resolve(resource))) {
            return;
        }
        plugin.saveResource(resource, false);
    }

    private void reportCorrectedLines(LanguageFileUpdates.Report report) {
        if (!report.updated().isEmpty()) {
            plugin.getSLF4JLogger()
                    .info(
                            "Corrected {} language lines nobody had changed: {}",
                            report.updated().size(),
                            report.updated());
        }
    }
}
