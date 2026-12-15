package com.uxplima.auth.adapter.outbound;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.Supplier;

import com.uxplima.uxmlib.health.HealthCheck;
import com.uxplima.uxmlib.health.HealthResult;

public final class PluginHealth {

    private PluginHealth() {}

    public static HealthCheck languages(IntSupplier found) {
        Objects.requireNonNull(found, "found");
        return check("languages", () -> {
            int count = found.getAsInt();
            return count == 0
                    ? HealthResult.fail("no language file was found: every line is the default the code carries")
                    : HealthResult.ok(count + " found");
        });
    }

    public static HealthCheck storage(BooleanSupplier answers) {
        Objects.requireNonNull(answers, "answers");
        return check(
                "storage",
                () -> answers.getAsBoolean()
                        ? HealthResult.ok("the database answered")
                        : HealthResult.fail("the database did not answer: nobody can register or log in"));
    }

    public static HealthCheck windows(IntSupplier read) {
        Objects.requireNonNull(read, "read");
        return check("windows", () -> {
            int count = read.getAsInt();
            return count == 0
                    ? HealthResult.warn("menus/info.conf was not read: staff read an account in lines")
                    : HealthResult.ok(count + " read");
        });
    }

    public static HealthCheck placeholders(BooleanSupplier published) {
        Objects.requireNonNull(published, "published");
        return check(
                "placeholders",
                () -> published.getAsBoolean()
                        ? HealthResult.ok("published")
                        : HealthResult.warn("PlaceholderAPI is not on this server, so the placeholders publish"
                                + " nothing: every other part of the plugin works"));
    }

    public static HealthCheck websiteHash(Supplier<WebsiteTable> website) {
        Objects.requireNonNull(website, "website");
        return check("website-hash", () -> {
            WebsiteTable table = website.get();
            if (table.weakHashWarning().isPresent()) {
                return HealthResult.warn("website-table.hash is sha256: every password here is one salted SHA-256,"
                        + " this plugin's own row too");
            }
            return HealthResult.ok(
                    table.enabled() ? "website-table.hash is " + table.hash().name() : "off");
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
