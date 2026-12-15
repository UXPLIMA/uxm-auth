package com.uxplima.auth.domain.premium;

import java.util.Objects;
import java.util.Optional;

import com.uxplima.auth.domain.name.PlayerName;

public record DomainMark(String mark, boolean atStart) {

    private static final int ROOM = 3;

    public DomainMark {
        Objects.requireNonNull(mark, "mark");
        if (mark.isEmpty() || mark.length() > MarkedName.LONGEST - ROOM) {
            throw new IllegalArgumentException(
                    "the mark must be from 1 to " + (MarkedName.LONGEST - ROOM) + " characters, got: \"" + mark + "\"");
        }
        if (mark.chars().anyMatch(c -> c <= ' ' || c > '~')) {
            throw new IllegalArgumentException(
                    "the mark holds a character the server refuses in a name, got: \"" + mark + "\"");
        }
    }

    public PlayerName on(PlayerName name) {
        Objects.requireNonNull(name, "name");
        return new PlayerName(atStart ? mark + name.value() : name.value() + mark);
    }

    public Optional<String> unmark(String marked) {
        Objects.requireNonNull(marked, "marked");
        if (marked.length() <= mark.length()) {
            return Optional.empty();
        }
        if (atStart) {
            return marked.startsWith(mark) ? Optional.of(marked.substring(mark.length())) : Optional.empty();
        }
        return marked.endsWith(mark)
                ? Optional.of(marked.substring(0, marked.length() - mark.length()))
                : Optional.empty();
    }

    public int longestName() {
        return MarkedName.LONGEST - mark.length();
    }
}
