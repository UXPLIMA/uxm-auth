package com.uxplima.auth.adapter.outbound;

import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Pattern;

import com.uxplima.uxmlib.storage.sql.Database;

public final class AuthDatabase {

    private static final Map<String, String> DRIVERS = Map.of(
            "sqlite", "org.sqlite.JDBC",
            "mariadb", "org.mariadb.jdbc.Driver",
            "mysql", "org.mariadb.jdbc.Driver",
            "postgresql", "org.postgresql.Driver",
            "h2", "org.h2.Driver");

    private static final Map<String, String> LIBRARIES = Map.of(
            "sqlite", Library.SQLITE,
            "mariadb", Library.MARIADB,
            "mysql", Library.MARIADB,
            "postgresql", Library.POSTGRESQL,
            "h2", Library.H2);

    private static final Pattern SCHEME = Pattern.compile("[a-z0-9]+");

    private AuthDatabase() {}

    public static Database open(PluginSettings.Storage storage, String poolName) {
        Objects.requireNonNull(storage, "storage");
        Objects.requireNonNull(poolName, "poolName");
        load(driverOf(storage.jdbcUrl(), "storage.jdbc-url"));
        Database database = pool(storage, poolName, storage.poolSize());
        if (!SchemaLock.shared(database.dialect())) {
            return AuthSchema.migrate(database);
        }
        try (Database lock = pool(storage, poolName + "-schema", 1)) {
            SchemaLock.holding(lock, () -> AuthSchema.migrate(database));
        }
        return database;
    }

    public static void importing(Database database, PluginSettings.Storage storage, String poolName, Runnable work) {
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(storage, "storage");
        Objects.requireNonNull(work, "work");
        if (!SchemaLock.shared(database.dialect())) {
            work.run();
            return;
        }
        try (Database lock = pool(storage, Objects.requireNonNull(poolName, "poolName") + "-import", 1)) {
            SchemaLock.holding(lock, SchemaLock.IMPORT, work);
        }
    }

    public static String libraryOf(String jdbcUrl, String key) {
        driverOf(jdbcUrl, key);
        return Objects.requireNonNull(LIBRARIES.get(schemeOf(jdbcUrl, key)));
    }

    private static Database pool(PluginSettings.Storage storage, String poolName, int size) {
        return Database.builder()
                .poolName(poolName)
                .jdbcUrl(addressOf(storage.jdbcUrl()))
                .username(storage.username())
                .password(storage.password())
                .maxPoolSize(size)
                .build();
    }

    static String driverOf(String jdbcUrl) {
        return driverOf(jdbcUrl, "storage.jdbc-url");
    }

    static String driverOf(String jdbcUrl, String key) {
        String scheme = schemeOf(jdbcUrl, key);
        String driver = DRIVERS.get(scheme);
        if (driver == null) {
            throw new IllegalArgumentException(key + " starts with jdbc:" + scheme
                    + ", and this plugin speaks sqlite, mysql, mariadb, postgresql and h2");
        }
        return driver;
    }

    static String addressOf(String jdbcUrl) {
        Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        return schemeOf(jdbcUrl, "storage.jdbc-url").equals("mysql")
                ? "jdbc:mariadb:" + jdbcUrl.substring("jdbc:mysql:".length())
                : jdbcUrl;
    }

    public static String shown(String jdbcUrl) {
        Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        String lower = jdbcUrl.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':', "jdbc:".length());
        if (!lower.startsWith("jdbc:")
                || colon < 0
                || !SCHEME.matcher(lower.substring("jdbc:".length(), colon)).matches()) {
            return "an address that does not start with jdbc:<database>:";
        }
        String scheme = lower.substring(0, colon);
        String rest = jdbcUrl.substring(colon + 1);
        if (!rest.startsWith("//")) {
            return scheme;
        }
        String authority = rest.substring(2).split("[/?;]", 2)[0];
        return scheme + "://" + authority.substring(authority.lastIndexOf('@') + 1);
    }

    private static String schemeOf(String jdbcUrl, String key) {
        Objects.requireNonNull(jdbcUrl, "jdbcUrl");
        String lower = jdbcUrl.toLowerCase(Locale.ROOT);
        int colon = lower.indexOf(':', "jdbc:".length());
        if (!lower.startsWith("jdbc:")
                || colon < 0
                || !SCHEME.matcher(lower.substring("jdbc:".length(), colon)).matches()) {
            throw new IllegalArgumentException(
                    key + " is not a JDBC address: it starts with jdbc:<database>:, such as jdbc:mysql://host/db");
        }
        return lower.substring("jdbc:".length(), colon);
    }

    static void load(String driver) {
        try {
            Class.forName(driver, true, AuthDatabase.class.getClassLoader());
        } catch (ClassNotFoundException missing) {
            throw new IllegalStateException(
                    "The " + driver + " driver was not loaded. It is fetched at the start, from Maven Central.",
                    missing);
        }
    }
}
