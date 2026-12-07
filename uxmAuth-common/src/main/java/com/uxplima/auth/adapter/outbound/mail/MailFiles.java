package com.uxplima.auth.adapter.outbound.mail;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

import com.uxplima.auth.application.port.Mailer;
import com.uxplima.uxmlib.config.ClasspathFiles;
import com.uxplima.uxmlib.config.ConfigException;

/**
 * The mails in the data folder, one file per kind and language: {@code login-code_tr.txt}. A file starts with a
 * {@code Subject:} line, then a blank line, then the body; {@code {code}} and the other placeholders are filled
 * in both. The languages are the files: an operator who writes {@code login-code_de.txt} has German mail. A
 * {@code login-code_tr.html} beside the text file is the same mail as a page, its values escaped as HTML; the
 * text stays as the part a program without HTML shows, and the subject is still the text file's.
 */
public final class MailFiles {

    /** Where the mails sit in the jar, and in the data folder. */
    public static final String FOLDER = "mail";

    private static final String SUBJECT = "Subject:";
    private static final String SUFFIX = ".txt";
    private static final String HTML = ".html";

    private final Path folder;

    /** @param folder the mail folder in the data folder */
    public MailFiles(Path folder) {
        this.folder = Objects.requireNonNull(folder, "folder");
    }

    /** A mail with its placeholders filled, and its page when the language has one. */
    public record Filled(String subject, String body, Optional<String> html) {
        public Filled {
            Objects.requireNonNull(subject, "subject");
            Objects.requireNonNull(body, "body");
            Objects.requireNonNull(html, "html");
        }
    }

    /**
     * Writes every mail the jar carries into the folder, never over one that is there.
     *
     * @return the files written, which is empty on every start after the first
     */
    public static List<Path> extractShipped(ClassLoader loader, Path folder) {
        Objects.requireNonNull(loader, "loader");
        Objects.requireNonNull(folder, "folder");
        List<Path> written = new ArrayList<>();
        for (String name : ClasspathFiles.list(loader, FOLDER)) {
            Path file = folder.resolve(name);
            if (!name.endsWith(SUFFIX) || Files.isRegularFile(file)) {
                continue;
            }
            try (InputStream shipped = loader.getResourceAsStream(FOLDER + "/" + name)) {
                if (shipped != null) {
                    Files.createDirectories(folder);
                    Files.copy(shipped, file);
                    written.add(file);
                }
            } catch (IOException unwritable) {
                throw new ConfigException("cannot write the mail file " + file, unwritable);
            }
        }
        return List.copyOf(written);
    }

    /**
     * The mail of this kind in the language, else in the server's own, else in English, with the values in
     * place; nothing when no text file of the kind can be read or one has no subject line. The page is the HTML
     * file of the same language as the text, so the two never tell the mail in different languages.
     */
    public Optional<Filled> fill(Mailer.Kind kind, Locale language, Locale fallback, Map<String, String> values) {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(values, "values");
        for (String tag : tags(language, fallback)) {
            String name = kind.file() + "_" + tag;
            Path file = folder.resolve(name + SUFFIX);
            if (Files.isRegularFile(file)) {
                Optional<String> page = text(folder.resolve(name + HTML)).map(html -> filled(html, escaped(values)));
                return read(file)
                        .map(mail -> new Filled(filled(mail.subject(), values), filled(mail.body(), values), page));
            }
        }
        return Optional.empty();
    }

    /** The tags to try in order: the whole language, its language alone, the server's, English. */
    private static Set<String> tags(Locale language, Locale fallback) {
        Set<String> tags = new LinkedHashSet<>();
        for (Locale locale : List.of(language, fallback, Locale.ENGLISH)) {
            tags.add(locale.toLanguageTag());
            tags.add(locale.getLanguage());
        }
        tags.remove("");
        tags.remove("und");
        return tags;
    }

    private static Optional<Filled> read(Path file) {
        Optional<String> read = text(file);
        if (read.isEmpty()) {
            return Optional.empty();
        }
        String text = read.get();
        int end = text.indexOf('\n');
        String first = end < 0 ? text : text.substring(0, end);
        if (!first.startsWith(SUBJECT)) {
            return Optional.empty();
        }
        String body = end < 0 ? "" : text.substring(end + 1);
        return Optional.of(new Filled(first.substring(SUBJECT.length()).strip(), body.strip(), Optional.empty()));
    }

    /** The file with LF line ends; nothing when it is missing or cannot be read. */
    private static Optional<String> text(Path file) {
        if (!Files.isRegularFile(file)) {
            return Optional.empty();
        }
        try {
            return Optional.of(Files.readString(file, StandardCharsets.UTF_8).replace("\r\n", "\n"));
        } catch (IOException unreadable) {
            return Optional.empty();
        }
    }

    /** The values as text inside HTML: a name or server name can never become markup. */
    private static Map<String, String> escaped(Map<String, String> values) {
        Map<String, String> escaped = new HashMap<>();
        values.forEach((key, value) -> escaped.put(key, escaped(value)));
        return escaped;
    }

    private static String escaped(String value) {
        StringBuilder text = new StringBuilder(value.length());
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&' -> text.append("&amp;");
                case '<' -> text.append("&lt;");
                case '>' -> text.append("&gt;");
                case '"' -> text.append("&quot;");
                case '\'' -> text.append("&#39;");
                default -> text.append(c);
            }
        }
        return text.toString();
    }

    private static String filled(String text, Map<String, String> values) {
        String filled = text;
        for (Map.Entry<String, String> value : values.entrySet()) {
            filled = filled.replace("{" + value.getKey() + "}", value.getValue());
        }
        return filled;
    }
}
