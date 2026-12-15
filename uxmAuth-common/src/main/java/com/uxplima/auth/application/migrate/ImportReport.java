package com.uxplima.auth.application.migrate;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public record ImportReport(
        String key,
        boolean alreadyDone,
        int read,
        int imported,
        int updated,
        int duplicates,
        int held,
        int refusedSecrets,
        List<String> refusedNames,
        int refusedNameCount,
        Map<String, Integer> unknownHashes) {

    public static final int NAMED = 20;

    public ImportReport {
        Objects.requireNonNull(key, "key");
        refusedNames = List.copyOf(refusedNames);
        unknownHashes = Map.copyOf(unknownHashes);
    }

    static ImportReport done(String key) {
        return new ImportReport(key, true, 0, 0, 0, 0, 0, 0, List.of(), 0, Map.of());
    }

    public boolean empty() {
        return !alreadyDone && read == 0;
    }
}
