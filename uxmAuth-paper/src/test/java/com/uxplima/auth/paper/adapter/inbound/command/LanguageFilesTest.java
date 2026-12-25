package com.uxplima.auth.paper.adapter.inbound.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.uxmlib.command.annotation.LanguageCoverage;
import org.junit.jupiter.api.Test;

class LanguageFilesTest {

    @Test
    void everyLanguageFileHasEveryLineAndDescribesEveryCommand() {
        assertThat(LanguageCoverage.missing(AdminCommand.class, List.of(Keys.values())))
                .isEmpty();
    }
}
