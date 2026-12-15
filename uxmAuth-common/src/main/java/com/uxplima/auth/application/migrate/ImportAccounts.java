package com.uxplima.auth.application.migrate;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Stream;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.application.port.ImportMarks;
import com.uxplima.auth.application.port.ImportSource;
import com.uxplima.auth.application.port.ImportedAccount;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.factor.TotpSecret;
import com.uxplima.auth.domain.hash.LegacyHashes;
import com.uxplima.auth.domain.hash.LegacyHashes.Read;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.NamePolicy;
import com.uxplima.auth.domain.name.NameVerdict;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.UuidScheme;
import org.jspecify.annotations.Nullable;

public final class ImportAccounts {

    private final AccountRepository accounts;
    private final Factors factors;
    private final ImportMarks marks;
    private final Supplier<NamePolicy> names;
    private final UuidScheme scheme;
    private final Clock clock;

    public ImportAccounts(
            AccountRepository accounts,
            Factors factors,
            ImportMarks marks,
            Supplier<NamePolicy> names,
            UuidScheme scheme,
            Clock clock) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.factors = Objects.requireNonNull(factors, "factors");
        this.marks = Objects.requireNonNull(marks, "marks");
        this.names = Objects.requireNonNull(names, "names");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    public ImportReport run(ImportSource source) {
        String key = Objects.requireNonNull(source, "source").key();
        if (marks.completed(key).isPresent()) {
            return ImportReport.done(key);
        }
        Tally tally = new Tally();
        Map<String, Picked> picked = new LinkedHashMap<>();
        try (Stream<ImportedAccount> rows = source.read()) {
            rows.forEach(row -> {
                tally.read++;
                pick(row, picked, tally);
            });
        }
        if (tally.read == 0) {
            return tally.report(key);
        }
        onePerPremiumId(picked, tally);
        picked.values().forEach(one -> write(one, key, tally));
        marks.complete(key, clock.instant());
        return tally.report(key);
    }

    private record Picked(PlayerName name, ImportedAccount row) {
        Instant seen() {
            return Objects.requireNonNullElse(row.lastLogin(), Instant.EPOCH);
        }
    }

    private void pick(ImportedAccount row, Map<String, Picked> picked, Tally tally) {
        if (!(names.get().check(row.name()) instanceof NameVerdict.Accepted accepted)) {
            tally.refused(row.name());
            return;
        }
        Picked one = new Picked(accepted.name(), row);
        Picked before = picked.putIfAbsent(accepted.name().key(), one);
        if (before != null) {
            tally.duplicates++;
            if (one.seen().isAfter(before.seen())) {
                picked.put(accepted.name().key(), one);
            }
        }
    }

    private static void onePerPremiumId(Map<String, Picked> picked, Tally tally) {
        Map<UUID, Picked> latest = new HashMap<>();
        for (Picked one : picked.values()) {
            UUID premiumId = one.row().premiumId();
            if (premiumId != null) {
                latest.merge(premiumId, one, (kept, next) -> next.seen().isAfter(kept.seen()) ? next : kept);
            }
        }
        picked.values().removeIf(one -> {
            UUID premiumId = one.row().premiumId();
            boolean older = premiumId != null && !one.equals(latest.get(premiumId));
            if (older) {
                tally.duplicates++;
            }
            return older;
        });
    }

    private void write(Picked one, String key, Tally tally) {
        Optional<Account> existing = accounts.findByName(one.name());
        if (existing.isPresent() && !marks.wrote(key, existing.get().id())) {
            tally.held++;
            return;
        }
        UUID premiumId = one.row().premiumId();
        if (premiumId != null
                && accounts.findByPremiumId(premiumId)
                        .filter(holder -> existing.map(Account::id)
                                .filter(holder.id()::equals)
                                .isEmpty())
                        .isPresent()) {
            tally.held++;
            return;
        }
        Account account = accountFor(one, existing);
        if (existing.isPresent()) {
            accounts.update(account);
            tally.updated++;
        } else if (accounts.findById(account.id()).isPresent()) {
            tally.held++;
            return;
        } else if (accounts.insert(account) instanceof AccountRepository.Inserted) {
            marks.written(key, account.id());
            tally.imported++;
        } else {
            tally.held++;
            return;
        }
        if (one.row().password() instanceof LegacyHashes.Unknown unknown) {
            tally.unknownHashes.merge(unknown.format(), 1, Integer::sum);
        }
        keepSecret(account.id(), one.row().totpSecret(), tally);
    }

    private Account accountFor(Picked one, Optional<Account> existing) {
        ImportedAccount row = one.row();
        UUID id = existing.map(Account::id)
                .or(() -> Optional.ofNullable(row.id()))
                .orElseGet(() -> scheme.idFor(one.name(), Optional.ofNullable(row.premiumId()), Optional.empty()));
        Instant registered = Optional.ofNullable(row.registeredAt())
                .or(() -> existing.map(Account::registeredAt))
                .orElseGet(clock::instant);
        String registeredFrom = existing.map(Account::registrationAddress)
                .orElseGet(() -> Objects.requireNonNullElse(row.lastAddress(), ""));
        return new Account(
                id,
                one.name(),
                row.premiumId() == null ? AccountKind.CRACKED : AccountKind.PREMIUM,
                row.premiumId(),
                hashOf(row.password()),
                registered,
                registeredFrom,
                row.lastLogin(),
                row.lastAddress());
    }

    private static @Nullable PasswordHash hashOf(@Nullable Read read) {
        return switch (read) {
            case null -> null;
            case LegacyHashes.Known known -> known.hash();
            case LegacyHashes.Unknown unknown -> unknown.kept();
        };
    }

    private void keepSecret(UUID account, @Nullable String secret, Tally tally) {
        if (secret == null || secret.isBlank()) {
            return;
        }
        try {
            factors.setApp(account, TotpSecret.fromBase32(secret.trim()));
        } catch (IllegalArgumentException notASecret) {
            tally.refusedSecrets++;
        }
    }

    private static final class Tally {
        int read;
        int imported;
        int updated;
        int duplicates;
        int held;
        int refusedSecrets;
        int refusedNameCount;
        final List<String> refusedNames = new ArrayList<>();
        final Map<String, Integer> unknownHashes = new LinkedHashMap<>();

        void refused(String name) {
            refusedNameCount++;
            if (refusedNames.size() < ImportReport.NAMED) {
                refusedNames.add(name);
            }
        }

        ImportReport report(String key) {
            return new ImportReport(
                    key,
                    false,
                    read,
                    imported,
                    updated,
                    duplicates,
                    held,
                    refusedSecrets,
                    refusedNames,
                    refusedNameCount,
                    unknownHashes);
        }
    }
}
