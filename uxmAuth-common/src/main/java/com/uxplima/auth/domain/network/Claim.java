package com.uxplima.auth.domain.network;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.domain.state.AuthMethod;

public record Claim(
        UUID id, String name, String server, Standing standing, Instant issued, String nonce, boolean dialogs) {

    public enum Direction {
        TO_SERVER("claim"),
        TO_PROXY("report");

        private final String tag;

        Direction(String tag) {
            this.tag = tag;
        }

        String tag() {
            return tag;
        }
    }

    public sealed interface Standing {}

    public record LoggedIn(AuthMethod method) implements Standing {
        public LoggedIn {
            Objects.requireNonNull(method, "method");
        }
    }

    public record Waiting(boolean unverified, boolean explain, boolean marked) implements Standing {}

    public record Code(AuthMethod method) implements Standing {
        public Code {
            Objects.requireNonNull(method, "method");
        }
    }

    private static final String VERSION = "v2";

    static final String OUTDATED = "v1|";

    private static final String SEPARATOR = "|";
    private static final int PARTS = 8;
    private static final String NO_DIALOGS = "no-dialogs";
    private static final String LOGGED_IN = "L:";
    private static final String WAITING = "W:";
    private static final String CODE = "C:";

    public Claim {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        server = Objects.requireNonNull(server, "server").strip().toLowerCase(Locale.ROOT);
        Objects.requireNonNull(standing, "standing");
        Objects.requireNonNull(issued, "issued");
        Objects.requireNonNull(nonce, "nonce");
        if (name.contains(SEPARATOR) || server.contains(SEPARATOR) || nonce.contains(SEPARATOR)) {
            throw new IllegalArgumentException("a claim's name, server and nonce cannot hold " + SEPARATOR);
        }
        if (server.isEmpty()) {
            throw new IllegalArgumentException("a claim names the server it is written for, or by");
        }
    }

    public Claim(UUID id, String name, String server, AuthMethod method, Instant issued, String nonce) {
        this(id, name, server, new LoggedIn(method), issued, nonce);
    }

    public Claim(UUID id, String name, String server, Standing standing, Instant issued, String nonce) {
        this(id, name, server, standing, issued, nonce, true);
    }

    public boolean names(String other) {
        return server.equals(Objects.requireNonNull(other, "other").strip().toLowerCase(Locale.ROOT));
    }

    String text(Direction direction) {
        String text = String.join(
                SEPARATOR,
                VERSION,
                Objects.requireNonNull(direction, "direction").tag(),
                server,
                id.toString(),
                name,
                standingText(),
                Long.toString(issued.toEpochMilli()),
                nonce);
        return dialogs ? text : text + SEPARATOR + NO_DIALOGS;
    }

    private String standingText() {
        return switch (standing) {
            case LoggedIn in -> LOGGED_IN + in.method().name();
            case Waiting waiting ->
                WAITING + flag(waiting.unverified()) + flag(waiting.explain()) + flag(waiting.marked());
            case Code code -> CODE + code.method().name();
        };
    }

    private static String flag(boolean on) {
        return on ? "1" : "0";
    }

    static Optional<Claim> parse(String text, Direction direction) {
        List<String> parts = List.of(text.split("\\|", -1));
        boolean dialogs = parts.size() == PARTS;
        if (!(dialogs || (parts.size() == PARTS + 1 && parts.get(PARTS).equals(NO_DIALOGS)))
                || !parts.get(0).equals(VERSION)
                || !parts.get(1).equals(direction.tag())) {
            return Optional.empty();
        }
        try {
            return standingOf(parts.get(5))
                    .map(standing -> new Claim(
                            UUID.fromString(parts.get(3)),
                            parts.get(4),
                            parts.get(2),
                            standing,
                            Instant.ofEpochMilli(Long.parseLong(parts.get(6))),
                            parts.get(7),
                            dialogs));
        } catch (IllegalArgumentException broken) {
            return Optional.empty();
        }
    }

    private static Optional<Standing> standingOf(String written) {
        if (written.startsWith(LOGGED_IN)) {
            return Optional.of(new LoggedIn(AuthMethod.valueOf(written.substring(LOGGED_IN.length()))));
        }
        if (written.startsWith(CODE)) {
            return Optional.of(new Code(AuthMethod.valueOf(written.substring(CODE.length()))));
        }
        String flags = written.startsWith(WAITING) ? written.substring(WAITING.length()) : "";
        if (!flags.matches("[01]{3}")) {
            return Optional.empty();
        }
        return Optional.of(new Waiting(flags.charAt(0) == '1', flags.charAt(1) == '1', flags.charAt(2) == '1'));
    }
}
