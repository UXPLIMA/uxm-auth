package com.uxplima.auth.domain.factor;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.random.RandomGenerator;

public final class BackupCodes {

    public static final String ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789";

    private static final int FEWEST = 1;
    private static final int MOST = 20;
    private static final int SHORTEST = 8;
    private static final int LONGEST = 16;

    private final int count;
    private final int length;

    public BackupCodes(int count, int length) {
        if (count < FEWEST || count > MOST) {
            throw new IllegalArgumentException("second-factor.backup-codes must be 1 to 20, not " + count);
        }
        if (length < SHORTEST || length > LONGEST) {
            throw new IllegalArgumentException("second-factor.backup-code-length must be 8 to 16, not " + length);
        }
        this.count = count;
        this.length = length;
    }

    public List<String> draw(RandomGenerator random) {
        Objects.requireNonNull(random, "random");
        Set<String> drawn = new LinkedHashSet<>();
        while (drawn.size() < count) {
            StringBuilder code = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                code.append(ALPHABET.charAt(random.nextInt(ALPHABET.length())));
            }
            drawn.add(code.toString());
        }
        return List.copyOf(drawn);
    }

    public Optional<String> read(String typed) {
        Objects.requireNonNull(typed, "typed");
        String code = typed.replace("-", "").replace(" ", "").toUpperCase(Locale.ROOT);
        if (code.length() != length || !code.chars().allMatch(c -> ALPHABET.indexOf(c) >= 0)) {
            return Optional.empty();
        }
        return Optional.of(code);
    }

    public static String shown(String code) {
        Objects.requireNonNull(code, "code");
        int half = code.length() / 2;
        return code.substring(0, half) + "-" + code.substring(half);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof BackupCodes that && count == that.count && length == that.length;
    }

    @Override
    public int hashCode() {
        return Objects.hash(count, length);
    }

    @Override
    public String toString() {
        return "BackupCodes[count=" + count + ", length=" + length + "]";
    }
}
