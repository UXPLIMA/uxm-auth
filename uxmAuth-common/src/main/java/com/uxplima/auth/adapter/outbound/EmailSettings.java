package com.uxplima.auth.adapter.outbound;

import java.time.Duration;
import java.util.List;
import java.util.Objects;

import com.uxplima.auth.application.mail.MailCodes;
import com.uxplima.auth.domain.mail.DomainRule;
import com.uxplima.uxmlib.config.HoconConfig;

public record EmailSettings(DomainRule domains, MailCodes.Settings codes, boolean required, int recoverPerHour) {
    public EmailSettings {
        Objects.requireNonNull(domains, "domains");
        Objects.requireNonNull(codes, "codes");
        if (recoverPerHour < 1 || recoverPerHour > 1000) {
            throw new IllegalArgumentException(
                    "email.recover-per-address-per-hour must be 1 to 1000, not " + recoverPerHour);
        }
    }

    static EmailSettings read(HoconConfig config) {
        return new EmailSettings(
                new DomainRule(
                        SettingsReader.list(config, "email", "allowed-domains", List.of()),
                        SettingsReader.list(config, "email", "denied-domains", List.of())),
                new MailCodes.Settings(
                        Duration.ofMinutes(config.getInt("email.code-minutes", 15)),
                        config.getInt("email.code-attempts", 5),
                        Duration.ofSeconds(config.getInt("email.cooldown-seconds", 60)),
                        config.getInt("email.code-length", 6),
                        config.getInt("email.codes-per-day", 5)),
                config.getBoolean("email.required-at-registration", false),
                config.getInt("email.recover-per-address-per-hour", 5));
    }
}
