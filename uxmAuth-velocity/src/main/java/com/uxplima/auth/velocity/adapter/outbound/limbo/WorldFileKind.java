package com.uxplima.auth.velocity.adapter.outbound.limbo;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

public enum WorldFileKind {
    WORLDEDIT_SCHEM,
    SCHEMATIC,
    STRUCTURE;

    public static Optional<WorldFileKind> of(String file) {
        String name = Objects.requireNonNull(file, "file").toLowerCase(Locale.ROOT);
        if (name.endsWith(".schem")) {
            return Optional.of(WORLDEDIT_SCHEM);
        }
        if (name.endsWith(".schematic")) {
            return Optional.of(SCHEMATIC);
        }
        if (name.endsWith(".nbt")) {
            return Optional.of(STRUCTURE);
        }
        return Optional.empty();
    }
}
