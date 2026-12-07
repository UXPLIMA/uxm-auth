package com.uxplima.auth.adapter.outbound.mail;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.uxplima.auth.application.port.Mailer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A mail is its text file, and its page when the operator wrote one in the same language. */
class MailFilesTest {

    private static final Locale TURKISH = Locale.forLanguageTag("tr");
    private static final Map<String, String> VALUES = Map.of("player", "Ayse", "code", "123456");

    @TempDir
    Path folder;

    private void write(String name, String text) throws IOException {
        Files.writeString(folder.resolve(name), text, StandardCharsets.UTF_8);
    }

    private Optional<MailFiles.Filled> fill(Locale language, Map<String, String> values) {
        return new MailFiles(folder).fill(Mailer.Kind.VERIFY, language, Locale.ENGLISH, values);
    }

    @Test
    void aTextFileAloneIsAMailWithoutAPage() throws IOException {
        write("verify_tr.txt", "Subject: Kod {code}\n\nMerhaba {player}");

        MailFiles.Filled mail = fill(TURKISH, VALUES).orElseThrow();

        assertThat(mail.subject()).isEqualTo("Kod 123456");
        assertThat(mail.body()).isEqualTo("Merhaba Ayse");
        assertThat(mail.html()).isEmpty();
    }

    @Test
    void aPageBesideTheTextIsFilledToo() throws IOException {
        write("verify_tr.txt", "Subject: Kod\n\nMerhaba {player}");
        write("verify_tr.html", "<p>Merhaba {player}</p><b>{code}</b>");

        MailFiles.Filled mail = fill(TURKISH, VALUES).orElseThrow();

        assertThat(mail.html()).contains("<p>Merhaba Ayse</p><b>123456</b>");
        assertThat(mail.body()).isEqualTo("Merhaba Ayse");
    }

    @Test
    void aValueNeverBecomesMarkupInThePage() throws IOException {
        write("verify_tr.txt", "Subject: Kod\n\n{server}");
        write("verify_tr.html", "<p>{server}</p>");

        MailFiles.Filled mail =
                fill(TURKISH, Map.of("server", "<b>A&B \"x\" 'y'</b>")).orElseThrow();

        assertThat(mail.html()).contains("<p>&lt;b&gt;A&amp;B &quot;x&quot; &#39;y&#39;&lt;/b&gt;</p>");
        assertThat(mail.body()).isEqualTo("<b>A&B \"x\" 'y'</b>");
    }

    @Test
    void thePageComesFromTheLanguageOfTheText() throws IOException {
        write("verify_en.txt", "Subject: Code\n\nHello");
        write("verify_tr.html", "<p>Merhaba</p>");

        MailFiles.Filled mail = fill(TURKISH, VALUES).orElseThrow();

        assertThat(mail.body()).isEqualTo("Hello");
        assertThat(mail.html()).isEmpty();
    }

    @Test
    void aPageWithoutATextIsNoMail() throws IOException {
        write("verify_tr.html", "<p>Merhaba</p>");

        assertThat(fill(TURKISH, VALUES)).isEmpty();
    }
}
