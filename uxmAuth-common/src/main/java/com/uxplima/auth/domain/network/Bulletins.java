package com.uxplima.auth.domain.network;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Bulletins {

    public record Sent(Bulletin bulletin, UUID origin, Instant issued) {
        public Sent {
            Objects.requireNonNull(bulletin, "bulletin");
            Objects.requireNonNull(origin, "origin");
            Objects.requireNonNull(issued, "issued");
        }
    }

    private static final String VERSION = "b2";
    private static final String SEPARATOR = "|";
    private static final String SESSIONS_ENDED = "S";
    private static final String LET_IN = "L";
    private static final String UNREGISTERED = "U";
    private static final String REJOIN = "R";
    private static final String ALERT = "A";
    private static final String OWNER = "owner";
    private static final UUID NOBODY = new UUID(0, 0);

    private static final int PARTS = 6;

    private final Claims claims;
    private final Map<String, Instant> opened = new ConcurrentHashMap<>();

    public Bulletins(Claims claims) {
        this.claims = Objects.requireNonNull(claims, "claims");
    }

    public String seal(Sent sent) {
        Objects.requireNonNull(sent, "sent");
        return claims.sealBulletin(
                switch (sent.bulletin()) {
                    case Bulletin.SessionsEnded ended ->
                        text(sent, SESSIONS_ENDED, ended.account(), ended.keep().orElse(""));
                    case Bulletin.LetIn letIn -> text(sent, LET_IN, letIn.account(), letIn.nonce());
                    case Bulletin.Unregistered removed ->
                        text(sent, UNREGISTERED, removed.account(), byText(removed.by()));
                    case Bulletin.Rejoin rejoin -> text(sent, REJOIN, rejoin.account(), byText(rejoin.by()));
                    case Bulletin.Alert alert -> text(sent, ALERT, NOBODY, AlertText.write(alert));
                });
    }

    private static String text(Sent sent, String kind, UUID account, String more) {
        return String.join(
                SEPARATOR,
                VERSION,
                kind,
                sent.origin().toString(),
                String.valueOf(sent.issued().toEpochMilli()),
                account.toString(),
                more);
    }

    public Optional<Sent> open(String sealed, Instant now) {
        Objects.requireNonNull(sealed, "sealed");
        Objects.requireNonNull(now, "now");
        return claims.unsealBulletin(sealed)
                .flatMap(Bulletins::parse)
                .filter(read -> claims.fresh(read.issued(), now))
                .filter(read -> firstTime(read, now));
    }

    private boolean firstTime(Sent read, Instant now) {
        if (!(read.bulletin() instanceof Bulletin.LetIn letIn)) {
            return true;
        }
        opened.entrySet().removeIf(kept -> !claims.fresh(kept.getValue(), now));
        AtomicBoolean first = new AtomicBoolean();
        opened.compute(letIn.nonce(), (nonce, before) -> {
            first.set(before == null);
            return before == null ? read.issued() : before;
        });
        return first.get();
    }

    private static String byText(Bulletin.By by) {
        return by == Bulletin.By.OWNER ? OWNER : "";
    }

    private static Optional<Bulletin.By> byOf(String more) {
        if (more.isEmpty()) {
            return Optional.of(Bulletin.By.STAFF);
        }
        return more.equals(OWNER) ? Optional.of(Bulletin.By.OWNER) : Optional.empty();
    }

    private static Optional<Sent> parse(String text) {
        List<String> parts = List.of(text.split("\\|", -1));
        if (parts.size() != PARTS || !parts.get(0).equals(VERSION)) {
            return Optional.empty();
        }
        try {
            UUID account = UUID.fromString(parts.get(4));
            String more = parts.get(5);
            Optional<Bulletin> bulletin =
                    switch (parts.get(1)) {
                        case SESSIONS_ENDED ->
                            Optional.of(new Bulletin.SessionsEnded(
                                    account, more.isEmpty() ? Optional.empty() : Optional.of(more)));
                        case LET_IN ->
                            more.isEmpty() ? Optional.empty() : Optional.of(new Bulletin.LetIn(account, more));
                        case UNREGISTERED -> byOf(more).<Bulletin>map(by -> new Bulletin.Unregistered(account, by));
                        case REJOIN -> byOf(more).<Bulletin>map(by -> new Bulletin.Rejoin(account, by));
                        case ALERT -> account.equals(NOBODY) ? AlertText.read(more) : Optional.empty();
                        default -> Optional.empty();
                    };
            return bulletin.map(read ->
                    new Sent(read, UUID.fromString(parts.get(2)), Instant.ofEpochMilli(Long.parseLong(parts.get(3)))));
        } catch (IllegalArgumentException unreadable) {
            return Optional.empty();
        }
    }
}
