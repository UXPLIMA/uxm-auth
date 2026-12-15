package com.uxplima.auth.adapter.outbound;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.uxmlib.storage.sql.Database;
import org.jspecify.annotations.Nullable;

public final class WebsiteAccounts implements AccountRepository {

    private final AccountRepository accounts;
    private final WebsiteRows rows;
    private final Clock clock;

    private WebsiteAccounts(AccountRepository accounts, WebsiteRows rows, Clock clock) {
        this.accounts = accounts;
        this.rows = rows;
        this.clock = clock;
    }

    public static AccountRepository beside(
            AccountRepository accounts, Database database, WebsiteTable website, Clock clock) {
        return Objects.requireNonNull(website, "website").enabled()
                ? over(accounts, database, website, clock)
                : accounts;
    }

    public static WebsiteAccounts over(
            AccountRepository accounts, Database database, WebsiteTable website, Clock clock) {
        WebsiteRows rows = new WebsiteRows(database, website);
        rows.prepare();
        return new WebsiteAccounts(
                Objects.requireNonNull(accounts, "accounts"), rows, Objects.requireNonNull(clock, "clock"));
    }

    @Override
    public Optional<Account> findByName(PlayerName name) {
        Optional<WebsiteRows.Row> row = rows.find(Objects.requireNonNull(name, "name"));
        Optional<Account> found = accounts.findByName(name);
        if (found.isPresent()) {
            return found.map(account -> withTheWebsites(account, row));
        }
        return row.flatMap(this::adopted);
    }

    private Optional<Account> adopted(WebsiteRows.Row row) {
        Optional<PlayerName> name = nameOf(row);
        if (name.isEmpty()) {
            return Optional.empty();
        }
        Instant now = clock.instant();
        Account made = new Account(
                        UuidScheme.offline(name.get()),
                        name.get(),
                        AccountKind.CRACKED,
                        null,
                        new PasswordHash(row.password()),
                        row.registeredAt() > 0 ? Instant.ofEpochMilli(row.registeredAt()) : now,
                        Objects.requireNonNullElse(row.registrationAddress(), ""),
                        row.lastLogin() > 0 ? Instant.ofEpochMilli(row.lastLogin()) : null,
                        row.lastAddress())
                .asUnverified();
        return switch (accounts.insert(made)) {
            case Inserted inserted -> {
                rows.link(made.id(), row);
                yield Optional.of(made);
            }
            case NameTaken taken -> findByName(taken.stored());
        };
    }

    private static Optional<PlayerName> nameOf(WebsiteRows.Row row) {
        for (String written : new String[] {row.realName(), row.name()}) {
            if (written != null && written.equalsIgnoreCase(row.name())) {
                try {
                    return Optional.of(new PlayerName(written));
                } catch (IllegalArgumentException notAName) {
                    // ignored
                }
            }
        }
        return Optional.empty();
    }

    private static boolean mirrored(Account account) {
        return account.kind() == AccountKind.CRACKED && account.password() != null;
    }

    private Optional<WebsiteRows.Row> ours(Account account, Optional<WebsiteRows.Row> row) {
        if (!mirrored(account)) {
            return Optional.empty();
        }
        Optional<WebsiteRows.Link> link = rows.link(account.id());
        if (row.isEmpty()) {
            if (link.isPresent()) {
                rows.unlink(account.id());
            }
            return Optional.empty();
        }
        WebsiteRows.Row found = row.get();
        if (link.isPresent() && link.get().binds(found)) {
            if (link.get().mark() == null) {
                rows.link(account.id(), found);
            }
            return row;
        }
        if (link.isPresent()) {
            rows.unlink(account.id());
        }
        PasswordHash own = account.password();
        if (own != null && own.encoded().equals(found.password())) {
            rows.link(account.id(), found);
            return row;
        }
        return Optional.empty();
    }

    private Account withTheWebsites(Account account, Optional<WebsiteRows.Row> row) {
        return ours(account, row)
                .map(found -> account.withPassword(new PasswordHash(found.password())))
                .orElse(account);
    }

    private Optional<Account> withTheWebsites(Optional<Account> account) {
        return account.map(found -> mirrored(found) ? withTheWebsites(found, rows.find(found.name())) : found);
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return withTheWebsites(accounts.findById(Objects.requireNonNull(id, "id")));
    }

    @Override
    public Optional<Account> findByPremiumId(UUID premiumId) {
        return withTheWebsites(accounts.findByPremiumId(Objects.requireNonNull(premiumId, "premiumId")));
    }

    @Override
    public Insert insert(Account account) {
        Insert result = accounts.insert(Objects.requireNonNull(account, "account"));
        if (result instanceof Inserted && !added(account)) {
            accounts.delete(account.id());
            return new NameTaken(
                    rows.find(account.name()).flatMap(WebsiteAccounts::nameOf).orElse(account.name()));
        }
        return result;
    }

    private boolean added(Account account) {
        PasswordHash password = account.password();
        if (password == null || !mirrored(account)) {
            return true;
        }
        if (!rows.add(account, password)) {
            return false;
        }
        rows.relink(account.id(), account.name());
        return true;
    }

    @Override
    public void update(Account account) {
        accounts.update(Objects.requireNonNull(account, "account"));
        PasswordHash password = account.password();
        if (password == null || !mirrored(account)) {
            return;
        }
        Optional<WebsiteRows.Row> row = rows.find(account.name());
        if (ours(account, row).isPresent()) {
            rows.write(account, password);
            rows.relink(account.id(), account.name());
        } else if (row.isEmpty()) {
            added(account);
        }
    }

    @Override
    public void markVerified(UUID id) {
        accounts.markVerified(id);
    }

    @Override
    public void recordLogin(UUID id, Instant at, String address) {
        accounts.recordLogin(id, at, address);
        accounts.findById(id).filter(WebsiteAccounts::mirrored).ifPresent(account -> {
            Optional<WebsiteRows.Row> row = rows.find(account.name());
            if (row.isEmpty() ? added(account) : ours(account, row).isPresent()) {
                rows.recordLogin(account.name(), at, address);
            }
        });
    }

    @Override
    public boolean replacePassword(UUID id, @Nullable PasswordHash expected, PasswordHash fresh) {
        Objects.requireNonNull(fresh, "fresh");
        Optional<Account> account =
                accounts.findById(Objects.requireNonNull(id, "id")).filter(WebsiteAccounts::mirrored);
        Optional<WebsiteRows.Row> row = account.flatMap(found -> rows.find(found.name()));
        Optional<WebsiteRows.Row> ours = account.flatMap(found -> ours(found, row));
        if (account.isEmpty() || ours.isEmpty()) {
            boolean replaced = accounts.replacePassword(id, expected, fresh);
            if (replaced && row.isEmpty()) {
                account.ifPresent(found -> added(found.withPassword(fresh)));
            }
            return replaced;
        }
        if (expected == null || !rows.replace(account.get().name(), expected.encoded(), fresh)) {
            return false;
        }
        rows.relink(id, account.get().name());
        accounts.update(account.get().withPassword(fresh));
        return true;
    }

    @Override
    public int countRegisteredFrom(String address, Instant since) {
        return accounts.countRegisteredFrom(address, since);
    }

    @Override
    public Insert rename(UUID id, PlayerName to, Instant at) {
        Optional<Account> before =
                accounts.findById(Objects.requireNonNull(id, "id")).filter(WebsiteAccounts::mirrored);
        Optional<WebsiteRows.Row> theirs =
                before.isPresent() ? rows.find(Objects.requireNonNull(to, "to")) : Optional.empty();
        if (theirs.isPresent()
                && !theirs.get().name().equalsIgnoreCase(before.get().name().value())) {
            return new NameTaken(nameOf(theirs.get()).orElse(to));
        }
        Optional<Account> moving = before.filter(
                account -> ours(account, rows.find(account.name())).isPresent());
        Insert result = accounts.rename(id, to, at);
        if (result instanceof Inserted) {
            moving.ifPresent(account -> rows.rename(account.name(), to));
        }
        return result;
    }

    @Override
    public Optional<PlayerName> renamedFrom(PlayerName old) {
        return accounts.renamedFrom(old);
    }

    @Override
    public Optional<Renamed> untoldRename(UUID id) {
        return accounts.untoldRename(id);
    }

    @Override
    public void markRenameTold(UUID id) {
        accounts.markRenameTold(id);
    }

    @Override
    public void delete(UUID id) {
        Optional<Account> gone = accounts.findById(Objects.requireNonNull(id, "id"))
                .filter(account -> ours(account, rows.find(account.name())).isPresent());
        accounts.delete(id);
        gone.ifPresent(account -> rows.delete(account.name()));
    }

    @Override
    public boolean deleteIfInactive(UUID id, Instant before) {
        Optional<Account> withRow = accounts.findById(Objects.requireNonNull(id, "id"))
                .filter(account -> ours(account, rows.find(account.name())).isPresent());
        boolean removed = accounts.deleteIfInactive(id, before);
        if (removed) {
            withRow.ifPresent(account -> rows.delete(account.name()));
        }
        return removed;
    }

    @Override
    public void moveId(UUID from, UUID to) {
        accounts.moveId(from, to);
    }

    @Override
    public boolean closed(UUID id) {
        return accounts.closed(id);
    }
}
