package com.uxplima.auth.application.migrate;

import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.uxplima.auth.application.port.DatabaseCopy;

public final class MoveDatabase {

    public sealed interface Moved {

        record Done(Map<String, Long> rows) implements Moved {
            public Done {
                rows = Map.copyOf(rows);
            }
        }

        record Refused(Refusal why) implements Moved {}

        record Changed(Map<String, Long> source, Map<String, Long> written) implements Moved {
            public Changed {
                source = Map.copyOf(source);
                written = Map.copyOf(written);
            }
        }
    }

    public enum Refusal {
        NO_TARGET,
        PLAYERS_ONLINE,
        TARGET_HOLDS_ROWS
    }

    private final IntSupplier online;
    private final Supplier<Optional<DatabaseCopy>> target;

    public MoveDatabase(IntSupplier online, Supplier<Optional<DatabaseCopy>> target) {
        this.online = Objects.requireNonNull(online, "online");
        this.target = Objects.requireNonNull(target, "target");
    }

    public Moved move() {
        if (online.getAsInt() > 0) {
            return new Moved.Refused(Refusal.PLAYERS_ONLINE);
        }
        Optional<DatabaseCopy> opened = target.get();
        if (opened.isEmpty()) {
            return new Moved.Refused(Refusal.NO_TARGET);
        }
        try (DatabaseCopy copy = opened.get()) {
            if (copy.targetRows().values().stream().anyMatch(rows -> rows > 0)) {
                return new Moved.Refused(Refusal.TARGET_HOLDS_ROWS);
            }
            Map<String, Long> before = copy.sourceRows();
            Map<String, Long> written = copy.copy();
            Map<String, Long> after = copy.sourceRows();
            return before.equals(written) && after.equals(written)
                    ? new Moved.Done(written)
                    : new Moved.Changed(after, written);
        }
    }
}
