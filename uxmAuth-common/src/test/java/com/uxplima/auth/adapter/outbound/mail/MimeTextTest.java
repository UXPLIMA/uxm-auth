package com.uxplima.auth.adapter.outbound.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.time.ZoneOffset;
import java.time.ZonedDateTime;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.Test;

/** A mail with a page carries the text and the page as alternatives; one without stays plain. */
class MimeTextTest {

    private static final ZonedDateTime DATE = ZonedDateTime.of(2026, 1, 2, 3, 4, 5, 0, ZoneOffset.UTC);
    private static final String BOUNDARY = "uxmauth-0123456789abcdef";

    private static String message(Optional<String> html) {
        return MimeText.message(
                "Sunucu",
                "mail@example.com",
                "player@example.com",
                "Kod",
                "Merhaba\nkod 1",
                html,
                DATE,
                "id@x",
                BOUNDARY);
    }

    /** The decoded bodies of the message, in order, with the content type of each. */
    private static List<String> parts(String message) {
        String start = "Content-Transfer-Encoding: base64\r\n\r\n";
        List<String> parts = new ArrayList<>();
        for (int at = message.indexOf(start); at >= 0; at = message.indexOf(start, at + 1)) {
            int typeAt = message.lastIndexOf("Content-Type: ", at) + "Content-Type: ".length();
            String type = message.substring(typeAt, message.indexOf(';', typeAt));
            String encoded = message.substring(at + start.length())
                    .lines()
                    .takeWhile(line -> !line.isEmpty() && !line.startsWith("--"))
                    .reduce("", String::concat);
            parts.add(type + " " + new String(Base64.getDecoder().decode(encoded), StandardCharsets.UTF_8));
        }
        return parts;
    }

    @Test
    void aMailWithoutAPageIsPlainText() {
        String message = message(Optional.empty());

        assertThat(message)
                .contains("Content-Type: text/plain; charset=UTF-8\r\n")
                .doesNotContain("multipart");
        assertThat(parts(message)).containsExactly("text/plain Merhaba\r\nkod 1");
    }

    @Test
    void aMailWithAPageCarriesTheTextFirstAndThePageLast() {
        String message = message(Optional.of("<p>Merhaba</p>\n<b>1</b>"));

        assertThat(message)
                .contains("Content-Type: multipart/alternative; boundary=\"" + BOUNDARY + "\"\r\n")
                .endsWith("--" + BOUNDARY + "--\r\n");
        assertThat(parts(message))
                .containsExactly("text/plain Merhaba\r\nkod 1", "text/html <p>Merhaba</p>\r\n<b>1</b>");
    }

    @Test
    void noLineOfAPagePassesTheLimit() {
        String message = message(Optional.of("<p>" + "x".repeat(2000) + "</p>"));

        assertThat(message.split("\r\n"))
                .allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(78));
    }
}
