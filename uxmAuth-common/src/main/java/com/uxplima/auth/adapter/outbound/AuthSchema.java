package com.uxplima.auth.adapter.outbound;

import java.util.Objects;

import com.uxplima.uxmlib.storage.migration.MigrationResources;
import com.uxplima.uxmlib.storage.migration.MigrationRunner;
import com.uxplima.uxmlib.storage.sql.Database;

public final class AuthSchema {

    public static final String MIGRATIONS = "db/migration";

    public static final String HISTORY = "uxmauth_schema_history";

    private AuthSchema() {}

    public static Database migrate(Database database) {
        Objects.requireNonNull(database, "database");
        new MigrationRunner(database, HISTORY)
                .apply(MigrationResources.loadRequired(AuthSchema.class.getClassLoader(), MIGRATIONS));
        return database;
    }
}
