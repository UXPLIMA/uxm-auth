package com.uxplima.auth.adapter.outbound;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.uxplima.auth.application.message.Keys;
import com.uxplima.uxmlib.health.HealthCheck;
import com.uxplima.uxmlib.health.HealthResult;

public final class PluginHealth {

    private PluginHealth() {}

    public static HealthCheck languages(IntSupplier found) {
        Objects.requireNonNull(found, "found");
        return check("languages", () -> {
            int count = found.getAsInt();
            return count == 0
                    ? HealthResult.fail(Keys.DOCTOR_LANGUAGES_NONE)
                    : HealthResult.ok(Keys.DOCTOR_LANGUAGES_FOUND, "count", count);
        });
    }

    public static HealthCheck storage(BooleanSupplier answers) {
        Objects.requireNonNull(answers, "answers");
        return check(
                "storage",
                () -> answers.getAsBoolean()
                        ? HealthResult.ok(Keys.DOCTOR_STORAGE_ANSWERED)
                        : HealthResult.fail(Keys.DOCTOR_STORAGE_SILENT));
    }

    public static HealthCheck windows(IntSupplier read) {
        Objects.requireNonNull(read, "read");
        return check("windows", () -> {
            int count = read.getAsInt();
            return count == 0
                    ? HealthResult.warn(Keys.DOCTOR_WINDOWS_NO_INFO)
                    : HealthResult.ok(Keys.DOCTOR_WINDOWS_READ, "count", count);
        });
    }

    public static HealthCheck placeholders(BooleanSupplier published) {
        Objects.requireNonNull(published, "published");
        return check(
                "placeholders",
                () -> published.getAsBoolean()
                        ? HealthResult.ok(Keys.DOCTOR_PLACEHOLDERS_PUBLISHED)
                        : HealthResult.warn(Keys.DOCTOR_PLACEHOLDERS_ABSENT));
    }

    public static HealthCheck websiteHash(Supplier<WebsiteTable> website) {
        Objects.requireNonNull(website, "website");
        return check("website-hash", () -> {
            WebsiteTable table = website.get();
            if (table.weakHashWarning().isPresent()) {
                return HealthResult.warn(Keys.DOCTOR_WEBSITE_HASH_WEAK);
            }
            return table.enabled()
                    ? HealthResult.ok(
                            Keys.DOCTOR_WEBSITE_HASH_SET, "hash", table.hash().name())
                    : HealthResult.ok(Keys.DOCTOR_WEBSITE_HASH_OFF);
        });
    }

    private static HealthCheck check(String name, Supplier<HealthResult> answer) {
        return new HealthCheck() {

            @Override
            public String name() {
                return name;
            }

            @Override
            public HealthResult check() {
                return answer.get();
            }
        };
    }
}
