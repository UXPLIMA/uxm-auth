package com.uxplima.auth.paper.adapter.outbound.log;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;

public final class PasswordMask {

    private static final String ISSUED = "issued server command: /";

    private static final String EXECUTE = "execute";

    private static final String RUN = "run";

    static final String HIDDEN = "***";

    public record Branches(Set<String> labels, Set<String> words) {
        public static final Branches NONE = new Branches(Set.of(), Set.of());

        public Branches {
            labels = Set.copyOf(labels);
            words = Set.copyOf(words);
        }
    }

    private final Supplier<Set<String>> labels;
    private final Supplier<Branches> branches;

    public PasswordMask(Supplier<Set<String>> labels) {
        this(labels, () -> Branches.NONE);
    }

    public PasswordMask(Supplier<Set<String>> labels, Supplier<Branches> branches) {
        this.labels = Objects.requireNonNull(labels, "labels");
        this.branches = Objects.requireNonNull(branches, "branches");
    }

    public String mask(String line) {
        Objects.requireNonNull(line, "line");
        int issued = line.indexOf(ISSUED);
        if (issued < 0) {
            return line;
        }
        int start = issued + ISSUED.length();
        List<int[]> words = words(line, start);
        Set<String> commands = labels.get();
        Branches carrying = branches.get();
        boolean wraps = !words.isEmpty() && EXECUTE.equals(bare(line, words.getFirst()));
        for (int at = 0; at + 1 < words.size(); at++) {
            if (at > 0 && !(wraps && RUN.equals(word(line, words.get(at - 1))))) {
                continue;
            }
            String bare = bare(line, words.get(at));
            if (commands.contains(bare)) {
                return hiddenAfter(line, words.get(at));
            }
            if (carrying.labels().contains(bare) && carrying.words().contains(word(line, words.get(at + 1)))) {
                return at + 2 < words.size() ? hiddenAfter(line, words.get(at + 1)) : line;
            }
        }
        return line;
    }

    private static List<int[]> words(String line, int from) {
        List<int[]> found = new ArrayList<>();
        int at = from;
        while (at < line.length()) {
            while (at < line.length() && Character.isWhitespace(line.charAt(at))) {
                at++;
            }
            int begin = at;
            while (at < line.length() && !Character.isWhitespace(line.charAt(at))) {
                at++;
            }
            if (at > begin) {
                found.add(new int[] {begin, at});
            }
        }
        return found;
    }

    private static String word(String line, int[] span) {
        return line.substring(span[0], span[1]).toLowerCase(Locale.ROOT);
    }

    private static String bare(String line, int[] span) {
        String word = word(line, span);
        return word.substring(word.indexOf(':') + 1);
    }

    private static String hiddenAfter(String line, int[] span) {
        return line.substring(0, span[1]) + " " + HIDDEN;
    }
}
