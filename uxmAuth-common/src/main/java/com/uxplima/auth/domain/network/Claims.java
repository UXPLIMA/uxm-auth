package com.uxplima.auth.domain.network;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Predicate;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

public final class Claims {

    public sealed interface Reading {

        record Valid(Claim claim) implements Reading {
            public Valid {
                Objects.requireNonNull(claim, "claim");
            }
        }

        record Refused(ClaimRefusal why) implements Reading {
            public Refused {
                Objects.requireNonNull(why, "why");
            }
        }
    }

    public static final String PROPERTY = "uxmauth";

    public static final String CHANNEL = "uxmauth:network";

    private static final String ALGORITHM = "HmacSHA256";

    private static final String CLAIM_LABEL = "uxmauth claim v2";
    private static final String REPORT_LABEL = "uxmauth report v2";
    private static final String BULLETIN_LABEL = "uxmauth bulletin v2";

    private static final Duration DRIFT = Duration.ofSeconds(5);

    private final byte[] claimKey;
    private final byte[] reportKey;
    private final byte[] bulletinKey;
    private final Duration fresh;
    private final Nonces seen;

    public Claims(NetworkSecret secret, Duration fresh) {
        this(secret, fresh, new Nonces());
    }

    public Claims(NetworkSecret secret, Duration fresh, Nonces seen) {
        Objects.requireNonNull(secret, "secret");
        this.fresh = Objects.requireNonNull(fresh, "fresh");
        this.seen = Objects.requireNonNull(seen, "seen");
        this.claimKey = mac(secret.key(), CLAIM_LABEL.getBytes(StandardCharsets.US_ASCII));
        this.reportKey = mac(secret.key(), REPORT_LABEL.getBytes(StandardCharsets.US_ASCII));
        this.bulletinKey = mac(secret.key(), BULLETIN_LABEL.getBytes(StandardCharsets.US_ASCII));
    }

    public String sign(Claim claim, Claim.Direction direction) {
        Objects.requireNonNull(claim, "claim");
        Objects.requireNonNull(direction, "direction");
        return seal(claim.text(direction), keyOf(direction));
    }

    public Reading read(String sealed, Claim.Direction direction, UUID id, String name, String server, Instant now) {
        Objects.requireNonNull(server, "server");
        return read(sealed, direction, id, name, claim -> claim.names(server), now);
    }

    public Reading readForAnyServer(String sealed, Claim.Direction direction, UUID id, String name, Instant now) {
        return read(sealed, direction, id, name, claim -> true, now);
    }

    private Reading read(
            String sealed, Claim.Direction direction, UUID id, String name, Predicate<Claim> forHere, Instant now) {
        Objects.requireNonNull(sealed, "sealed");
        Objects.requireNonNull(direction, "direction");
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(now, "now");
        int dot = sealed.indexOf('.');
        Optional<byte[]> text = decode(dot < 0 ? "" : sealed.substring(0, dot));
        Optional<byte[]> signature = decode(dot < 0 ? "" : sealed.substring(dot + 1));
        if (text.isEmpty() || signature.isEmpty()) {
            return new Reading.Refused(ClaimRefusal.MALFORMED);
        }
        String written = new String(text.get(), StandardCharsets.UTF_8);
        if (!MessageDigest.isEqual(signature.get(), mac(keyOf(direction), text.get()))) {
            return new Reading.Refused(
                    written.startsWith(Claim.OUTDATED) ? ClaimRefusal.OUTDATED : ClaimRefusal.BAD_SIGNATURE);
        }
        Optional<Claim> claim = Claim.parse(written, direction);
        if (claim.isEmpty()) {
            return new Reading.Refused(ClaimRefusal.MALFORMED);
        }
        Claim read = claim.get();
        if (!fresh(read.issued(), now)) {
            return new Reading.Refused(ClaimRefusal.STALE);
        }
        if (!read.id().equals(id) || !read.name().equals(name)) {
            return new Reading.Refused(ClaimRefusal.NOT_THIS_PLAYER);
        }
        if (!forHere.test(read)) {
            return new Reading.Refused(ClaimRefusal.WRONG_SERVER);
        }
        if (!seen.first(read.nonce(), read.issued().plus(fresh), now)) {
            return new Reading.Refused(ClaimRefusal.REPLAYED);
        }
        return new Reading.Valid(read);
    }

    boolean fresh(Instant issued, Instant now) {
        return !now.isAfter(issued.plus(fresh)) && !issued.isAfter(now.plus(DRIFT));
    }

    Optional<String> unsealBulletin(String sealed) {
        int dot = sealed.indexOf('.');
        Optional<byte[]> text = decode(dot < 0 ? "" : sealed.substring(0, dot));
        Optional<byte[]> signature = decode(dot < 0 ? "" : sealed.substring(dot + 1));
        if (text.isEmpty()
                || signature.isEmpty()
                || !MessageDigest.isEqual(signature.get(), mac(bulletinKey, text.get()))) {
            return Optional.empty();
        }
        return Optional.of(new String(text.get(), StandardCharsets.UTF_8));
    }

    String sealBulletin(String text) {
        return seal(text, bulletinKey);
    }

    private byte[] keyOf(Claim.Direction direction) {
        return switch (direction) {
            case TO_SERVER -> claimKey;
            case TO_PROXY -> reportKey;
        };
    }

    private static String seal(String text, byte[] key) {
        byte[] bytes = Objects.requireNonNull(text, "text").getBytes(StandardCharsets.UTF_8);
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return encoder.encodeToString(bytes) + "." + encoder.encodeToString(mac(key, bytes));
    }

    private static Optional<byte[]> decode(String part) {
        if (part.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(Base64.getUrlDecoder().decode(part));
        } catch (IllegalArgumentException notBase64) {
            return Optional.empty();
        }
    }

    private static byte[] mac(byte[] key, byte[] text) {
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(new SecretKeySpec(key, ALGORITHM));
            return mac.doFinal(text);
        } catch (GeneralSecurityException missing) {
            throw new IllegalStateException("This Java has no " + ALGORITHM + ", which every Java must have", missing);
        }
    }
}
