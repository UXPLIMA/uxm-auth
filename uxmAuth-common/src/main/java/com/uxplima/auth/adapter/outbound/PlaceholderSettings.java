package com.uxplima.auth.adapter.outbound;

import java.time.format.DateTimeFormatter;
import java.util.Objects;

import com.uxplima.uxmlib.config.HoconConfig;

public record PlaceholderSettings(String datePattern) {
    public PlaceholderSettings {
        Objects.requireNonNull(datePattern, "datePattern");
        try {
            var unused = DateTimeFormatter.ofPattern(datePattern);
        } catch (IllegalArgumentException notAPattern) {
            throw new IllegalArgumentException(
                    "placeholders.date-format is no date pattern: " + datePattern, notAPattern);
        }
    }

    public DateTimeFormatter dates() {
        return DateTimeFormatter.ofPattern(datePattern);
    }

    static PlaceholderSettings read(HoconConfig config) {
        return new PlaceholderSettings(config.getString("placeholders.date-format", "yyyy-MM-dd HH:mm"));
    }
}
