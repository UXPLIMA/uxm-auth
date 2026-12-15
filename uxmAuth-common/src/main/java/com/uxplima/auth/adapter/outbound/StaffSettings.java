package com.uxplima.auth.adapter.outbound;

import java.time.Duration;
import java.time.format.DateTimeFormatter;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import com.uxplima.auth.application.staff.AccountInfo;
import com.uxplima.auth.application.staff.Alerts;
import com.uxplima.auth.application.staff.StaffAction;
import com.uxplima.uxmlib.config.HoconConfig;

public record StaffSettings(
        Duration historyKeep,
        AccountInfo.Settings info,
        String datePattern,
        Set<StaffAction> inGame,
        Alerts.Settings alerts) {
    public StaffSettings {
        Objects.requireNonNull(historyKeep, "historyKeep");
        Objects.requireNonNull(alerts, "alerts");
        Objects.requireNonNull(info, "info");
        Objects.requireNonNull(datePattern, "datePattern");
        inGame = Set.copyOf(inGame);
        try {
            var unused = DateTimeFormatter.ofPattern(datePattern);
        } catch (IllegalArgumentException notAPattern) {
            throw new IllegalArgumentException("staff.date-format is no date pattern: " + datePattern, notAPattern);
        }
    }

    public DateTimeFormatter dates() {
        return DateTimeFormatter.ofPattern(datePattern);
    }

    public boolean allowsInGame(StaffAction action) {
        return !Objects.requireNonNull(action, "action").destructive() || inGame.contains(action);
    }

    static StaffSettings read(HoconConfig config) {
        return new StaffSettings(
                Duration.ofDays(SettingsReader.positive(config, "history.keep-days", 90)),
                new AccountInfo.Settings(
                        SettingsReader.positive(config, "staff.recent-logins", 10),
                        SettingsReader.positive(config, "staff.alts-shown", 20)),
                config.getString("staff.date-format", "yyyy-MM-dd HH:mm"),
                inGame(config),
                alerts(config));
    }

    private static Alerts.Settings alerts(HoconConfig config) {
        int shared = config.getInt("alerts.shared-address-accounts", 3);
        if (shared < 0 || shared == 1) {
            throw new IllegalArgumentException(
                    "alerts.shared-address-accounts must be 0 for off, or at least 2, got: " + shared);
        }
        return new Alerts.Settings(
                config.getBoolean("alerts.failed-login", true),
                Duration.ofSeconds(SettingsReader.positive(config, "alerts.failed-login-window-seconds", 60)),
                config.getBoolean("alerts.ban", true),
                shared,
                config.getBoolean("alerts.staff-actions", true));
    }

    private static Set<StaffAction> inGame(HoconConfig config) {
        Set<StaffAction> opened = EnumSet.noneOf(StaffAction.class);
        for (String key : config.getList("staff.in-game", String.class)) {
            opened.add(StaffAction.named(key)
                    .orElseThrow(() -> new IllegalArgumentException("staff.in-game names no staff command: " + key)));
        }
        return opened;
    }
}
