package com.uxplima.auth.domain.factor;

import java.util.Arrays;
import java.util.Objects;

public final class TotpSecret {

    private static final int SHORTEST = 10;

    private final byte[] bytes;

    public TotpSecret(byte[] bytes) {
        Objects.requireNonNull(bytes, "bytes");
        if (bytes.length < SHORTEST) {
            throw new IllegalArgumentException(
                    "a second-factor secret needs at least " + SHORTEST + " bytes, got " + bytes.length);
        }
        this.bytes = bytes.clone();
    }

    public static TotpSecret fromBase32(String text) {
        return new TotpSecret(Base32.decode(Objects.requireNonNull(text, "text")));
    }

    public byte[] bytes() {
        return bytes.clone();
    }

    public String base32() {
        return Base32.encode(bytes);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof TotpSecret that && Arrays.equals(bytes, that.bytes);
    }

    @Override
    public int hashCode() {
        return Arrays.hashCode(bytes);
    }

    @Override
    public String toString() {
        return "TotpSecret[hidden]";
    }
}
