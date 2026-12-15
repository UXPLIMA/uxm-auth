package com.uxplima.auth.adapter.outbound;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Objects;

import com.uxplima.uxmlib.storage.StorageException;
import com.uxplima.uxmlib.storage.sql.Database;
import com.uxplima.uxmlib.storage.sql.Dialect;

final class SchemaLock {

    record Lock(String work, String name, long key) {}

    static final Lock SCHEMA = new Lock("schema", "uxmauth_schema", 0x7578_6d61_7574_6801L);

    static final Lock IMPORT = new Lock("import", "uxmauth_import", 0x7578_6d61_7574_6802L);

    private static final int WAIT_SECONDS = 300;

    private SchemaLock() {}

    static boolean shared(Dialect dialect) {
        return dialect == Dialect.MYSQL || dialect == Dialect.POSTGRES;
    }

    static void holding(Database database, Runnable migrations) {
        holding(database, SCHEMA, migrations);
    }

    static void holding(Database database, Lock lock, Runnable work) {
        Objects.requireNonNull(database, "database");
        Objects.requireNonNull(lock, "lock");
        Objects.requireNonNull(work, "work");
        switch (database.dialect()) {
            case MYSQL -> held(database, lock, work, "SELECT GET_LOCK(?, ?)", "SELECT RELEASE_LOCK(?)", true);
            case POSTGRES ->
                held(database, lock, work, "SELECT pg_advisory_lock(?)", "SELECT pg_advisory_unlock(?)", false);
            case SQLITE, H2, GENERIC -> work.run();
        }
    }

    private static void held(Database database, Lock lock, Runnable work, String take, String give, boolean named) {
        try (Connection connection = database.connection()) {
            if (!ask(connection, lock, take, named, true)) {
                throw new StorageException(
                        "another server kept the " + lock.work() + " lock for " + WAIT_SECONDS
                                + " seconds; start this one again once that one is up",
                        new SQLException(lock.name()));
            }
            try {
                work.run();
            } finally {
                ask(connection, lock, give, named, false);
            }
        } catch (SQLException failure) {
            throw new StorageException("the " + lock.work() + " lock could not be taken", failure);
        }
    }

    private static boolean ask(Connection connection, Lock lock, String sql, boolean named, boolean waiting)
            throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            if (named) {
                statement.setString(1, lock.name());
                if (waiting) {
                    statement.setInt(2, WAIT_SECONDS);
                }
            } else {
                statement.setLong(1, lock.key());
            }
            try (ResultSet answer = statement.executeQuery()) {
                return !named || (answer.next() && answer.getInt(1) == 1);
            }
        }
    }
}
