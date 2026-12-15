package com.uxplima.auth.adapter.outbound;

import java.util.Arrays;
import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.application.port.SchemeRecord;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.uxmlib.storage.StorageException;
import com.uxplima.uxmlib.storage.sql.Database;

public final class RecordedScheme implements SchemeRecord {

    private static final String KEY = "uuid-scheme";
    private static final String READ = "SELECT meta_value FROM uxmauth_meta WHERE meta_key = ?";
    private static final String WRITE = "INSERT INTO uxmauth_meta (meta_key, meta_value) VALUES (?, ?)";
    private static final String REPLACE = "UPDATE uxmauth_meta SET meta_value = ? WHERE meta_key = ?";

    private final Database database;

    public RecordedScheme(Database database) {
        this.database = Objects.requireNonNull(database, "database");
    }

    @Override
    public Optional<UuidScheme> recorded() {
        return database.transaction(sql -> sql.queryFirst(
                        READ, statement -> statement.setString(1, KEY), row -> row.getString("meta_value")))
                .map(RecordedScheme::scheme);
    }

    public void check(UuidScheme configured) {
        Objects.requireNonNull(configured, "configured");
        Optional<UuidScheme> recorded = recorded();
        if (recorded.isEmpty()) {
            try {
                database.inTransaction(sql -> sql.update(WRITE, statement -> {
                    statement.setString(1, KEY);
                    statement.setString(2, configured.key());
                }));
                return;
            } catch (StorageException lost) {
                recorded = recorded();
                if (recorded.isEmpty()) {
                    throw lost;
                }
            }
        }
        if (recorded.get() != configured) {
            throw new SchemeChanged("ownership.uuid-scheme is " + configured.key() + ", and the accounts were "
                    + "made under " + recorded.get().key() + ". Changing it would give every player a new UUID and "
                    + "an empty inventory in every other plugin. Put "
                    + recorded.get().key()
                    + " back to keep them. To move them to "
                    + configured.key()
                    + ", put "
                    + recorded.get().key()
                    + " back and start, run /uxmauth uuidscheme "
                    + configured.key()
                    + " from the console, then write "
                    + configured.key()
                    + " here and restart.");
        }
    }

    @Override
    public void replace(UuidScheme scheme) {
        Objects.requireNonNull(scheme, "scheme");
        int replaced = database.transaction(sql -> sql.update(REPLACE, statement -> {
            statement.setString(1, scheme.key());
            statement.setString(2, KEY);
        }));
        if (replaced == 0) {
            check(scheme);
        }
    }

    private static UuidScheme scheme(String written) {
        return Arrays.stream(UuidScheme.values())
                .filter(scheme -> scheme.key().equals(written))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "The database records the UUID scheme " + written + ", which this plugin does not know"));
    }
}
