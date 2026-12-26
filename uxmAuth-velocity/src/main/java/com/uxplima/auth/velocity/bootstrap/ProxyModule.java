package com.uxplima.auth.velocity.bootstrap;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

import com.uxplima.auth.adapter.outbound.AuthDatabase;
import com.uxplima.auth.adapter.outbound.CommandFile;
import com.uxplima.auth.adapter.outbound.Library;
import com.uxplima.auth.adapter.outbound.PluginSettings;
import com.uxplima.auth.adapter.outbound.RecordedScheme;
import com.uxplima.auth.adapter.outbound.SchemeChanged;
import com.uxplima.auth.adapter.outbound.mail.MailFiles;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.velocity.adapter.outbound.LibraryFolder;
import com.uxplima.auth.velocity.adapter.outbound.ProxyLocales;
import com.uxplima.uxmlib.config.FeatureFiles;
import com.uxplima.uxmlib.storage.sql.Database;
import com.uxplima.uxmlib.text.language.LanguageFileUpdates;
import com.uxplima.uxmlib.text.language.Languages;
import com.uxplima.uxmlib.text.message.MessageCatalog;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;
import com.uxplima.uxmlib.text.style.Theme;
import com.uxplima.uxmlib.text.style.ThemeFiles;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurateException;

final class ProxyModule {

    private static final String CONFIG = "config.conf";
    private static final String COMMANDS = "commands.conf";
    private static final String COMMON_PASSWORDS = "passwords/common.txt";
    private static final String MESSAGES = "messages";
    private static final String THEME_FOLDER = "uxmTheme";
    private static final String POOL = "uxmAuth";
    private static final String LIBRARIES = "libraries";

    private final Object plugin;
    private final ProxyServer proxy;
    private final Logger logger;
    private final Path folder;
    private @Nullable Database database;
    private @Nullable Messages messages;
    private @Nullable ProxyGraph graph;

    ProxyModule(Object plugin, ProxyServer proxy, Logger logger, Path folder) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.proxy = Objects.requireNonNull(proxy, "proxy");
        this.logger = Objects.requireNonNull(logger, "logger");
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    boolean wire() {
        extractDefaults();
        LibraryFolder libraries = new LibraryFolder(folder.resolve(LIBRARIES), LibraryFolder.web(), logger);
        load(libraries, Set.of(Library.BOUNCY_CASTLE));
        PluginSettings settings = new PluginSettings(folder.resolve(CONFIG));
        Messages words = new Messages(
                catalog(settings), new ProxyLocales(() -> settings.current().language()));
        this.messages = words;
        load(libraries, wanted(settings.current()));
        Database opened = AuthDatabase.open(settings.current().storage(), POOL);
        try {
            new RecordedScheme(opened).check(settings.current().ownership().uuidScheme());
        } catch (SchemeChanged changed) {
            opened.close();
            logger.error(changed.getMessage());
            return false;
        }
        this.database = opened;
        warnOfAFileDatabase(settings.current().storage());
        PluginSettings.Importing importing = settings.current().importing();
        if (!importing.accounts().source().isEmpty()
                || !importing.premium().source().isEmpty()) {
            logger.warn("An import source is set, and the proxy imports nothing. Set it in config.conf on a server"
                    + " behind the proxy instead.");
        }
        settings.current().protection().problems().forEach(logger::warn);
        ProxyGraph network = new ProxyGraph(plugin, proxy, logger, folder);
        this.graph = network;
        if (!opened(network, settings, opened, words)) {
            return false;
        }
        proxy.getEventManager().register(plugin, ProxyShutdownEvent.class, this::onShutdown);
        return true;
    }

    private void load(LibraryFolder libraries, Set<String> names) {
        for (Library library : Library.all()) {
            if (names.contains(library.name())) {
                proxy.getPluginManager().addToClasspath(plugin, libraries.fetch(library));
            }
        }
    }

    static Set<String> wanted(PluginSettings.Snapshot settings) {
        Set<String> wanted = new HashSet<>();
        wanted.add(AuthDatabase.libraryOf(settings.storage().jdbcUrl(), "storage.jdbc-url"));
        if (settings.blysis().enabled()) {
            wanted.add(AuthDatabase.libraryOf(settings.blysis().jdbcUrl(), "blysis.jdbc-url"));
        }
        if (settings.network().redis().on()) {
            wanted.addAll(Library.REDIS);
        }
        return wanted;
    }

    private boolean opened(ProxyGraph network, PluginSettings settings, Database database, Messages words) {
        try {
            network.open(settings, database, words);
            return true;
        } catch (NoWaitingWorld unbuilt) {
            shutdown();
            Throwable cause = unbuilt.getCause();
            if (cause == null) {
                logger.error(unbuilt.getMessage());
            } else {
                logger.error(unbuilt.getMessage(), cause);
            }
            return false;
        }
    }

    void onShutdown(ProxyShutdownEvent event) {
        Objects.requireNonNull(event, "event");
        shutdown();
    }

    void shutdown() {
        ProxyGraph network = graph;
        if (network != null) {
            network.close();
            graph = null;
        }
        Database open = database;
        if (open != null) {
            open.close();
            database = null;
        }
    }

    @Nullable Database database() {
        return database;
    }

    @Nullable Messages messages() {
        return messages;
    }

    private void warnOfAFileDatabase(PluginSettings.Storage storage) {
        String url = storage.jdbcUrl().toLowerCase(Locale.ROOT);
        if (url.startsWith("jdbc:sqlite:") || url.startsWith("jdbc:h2:")) {
            logger.warn("storage.jdbc-url is a file on this machine. The proxy and every server behind it must read"
                    + " one database: point them all at one MySQL, MariaDB or PostgreSQL.");
        }
    }

    private MessageCatalog catalog(PluginSettings settings) {
        Locale fallback = settings.current().defaultLocale();
        Languages languages =
                languagesIn(folder.resolve(MESSAGES), fallback, getClass().getClassLoader());
        for (String problem : languages.problems()) {
            logger.warn(problem);
        }
        return new Styler(theme()).style(languages.catalog(), List.of(Keys.values()), languages.entries(), fallback);
    }

    static Languages languagesIn(Path messages, Locale defaultLocale, ClassLoader resources) {
        return Languages.load(messages, defaultLocale, resources, MESSAGES);
    }

    private Theme theme() {
        try {
            return ThemeFiles.load(ThemeFiles.shared(folder, THEME_FOLDER), ThemeFiles.own(folder));
        } catch (ConfigurateException | IllegalArgumentException unreadable) {
            logger.warn("Cannot read theme.conf. The shipped palette is used.", unreadable);
            return Theme.defaults();
        }
    }

    private void extractDefaults() {
        copyIfAbsent(CONFIG, folder.resolve(CONFIG));
        copyIfAbsent(COMMANDS, folder.resolve(COMMANDS));
        copyIfAbsent(COMMON_PASSWORDS, folder.resolve(COMMON_PASSWORDS));
        try {
            if (PluginSettings.bringUpToDate(folder.resolve(CONFIG), getClass().getClassLoader())) {
                logger.info("config.conf has the keys this release adds. Nothing you wrote changed, and the file as it"
                        + " was is in backups/.");
            }
        } catch (RuntimeException unreadable) {
            logger.warn("config.conf could not be brought up to date: {}", unreadable.getMessage());
        }
        splitFeatureFiles();
        mergeShippedCommands();
        copyIfAbsent("theme.conf", ThemeFiles.shared(folder, THEME_FOLDER));
        reportCorrectedLines(
                LanguageFileUpdates.bringUpToDate(getClass().getClassLoader(), MESSAGES, folder.resolve(MESSAGES)));
        MailFiles.extractShipped(getClass().getClassLoader(), folder.resolve(MailFiles.FOLDER));
    }

    private void splitFeatureFiles() {
        try {
            List<String> moved = FeatureFiles.moveOut(folder.resolve(CONFIG), PluginSettings.FEATURE_FILES);
            if (!moved.isEmpty()) {
                logger.info("Moved these settings out of config.conf into their own files: {}.", moved);
            }
            for (String block : PluginSettings.FEATURE_FILES) {
                copyIfAbsent(FeatureFiles.file(block), folder.resolve(FeatureFiles.file(block)));
            }
            List<String> added =
                    PluginSettings.bringFeatureFilesUpToDate(folder, getClass().getClassLoader());
            if (!added.isEmpty()) {
                logger.info(
                        "{} have the keys this release adds. Nothing you wrote changed, and each file as it was"
                                + " is in backups/.",
                        added);
            }
        } catch (RuntimeException unreadable) {
            logger.warn("The feature files could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void mergeShippedCommands() {
        try {
            if (CommandFile.bringUpToDate(folder.resolve(COMMANDS), getClass().getClassLoader())) {
                logger.info("commands.conf has the commands this release adds. Nothing you wrote changed, and the"
                        + " file as it was is in backups/.");
            }
        } catch (RuntimeException unreadable) {
            logger.warn("commands.conf could not be brought up to date: {}", unreadable.getMessage());
        }
    }

    private void copyIfAbsent(String resource, Path target) {
        if (Files.isRegularFile(target)) {
            return;
        }
        try (InputStream shipped = getClass().getClassLoader().getResourceAsStream(resource)) {
            if (shipped == null) {
                return;
            }
            Path parent = target.getParent();
            if (parent != null) {
                Files.createDirectories(parent);
            }
            Files.copy(shipped, target);
        } catch (IOException unwritable) {
            logger.warn("Cannot write {}. The shipped one is used.", target, unwritable);
        }
    }

    private void reportCorrectedLines(LanguageFileUpdates.Report report) {
        if (!report.updated().isEmpty()) {
            logger.info(
                    "Corrected {} language lines nobody had changed: {}",
                    report.updated().size(),
                    report.updated());
        }
    }
}
