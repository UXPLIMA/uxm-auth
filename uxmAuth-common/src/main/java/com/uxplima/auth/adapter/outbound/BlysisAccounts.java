package com.uxplima.auth.adapter.outbound;

import java.time.Clock;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.uxmlib.storage.StorageException;
import com.uxplima.uxmlib.storage.sql.Database;
import org.jspecify.annotations.Nullable;

public final class BlysisAccounts implements AccountRepository, AutoCloseable {

    private final AccountRepository accounts;
    private final Database own;
    private final @Nullable Database site;
    private final BlysisMembers members;
    private final BlysisSettings settings;
    private final Clock clock;

    private BlysisAccounts(
            AccountRepository accounts,
            Database own,
            @Nullable Database site,
            BlysisMembers members,
            BlysisSettings settings,
            Clock clock) {
        this.accounts = accounts;
        this.own = own;
        this.site = site;
        this.members = members;
        this.settings = settings;
        this.clock = clock;
    }

    public static BlysisAccounts open(
            AccountRepository accounts,
            Database own,
            BlysisSettings settings,
            Clock clock,
            String poolName,
            Consumer<String> warn) {
        Objects.requireNonNull(settings, "settings");
        Objects.requireNonNull(warn, "warn");
        AuthDatabase.load(AuthDatabase.driverOf(settings.jdbcUrl(), "blysis.jdbc-url"));
        Database site;
        try {
            site = Database.builder()
                    .poolName(Objects.requireNonNull(poolName, "poolName") + "-blysis")
                    .jdbcUrl(AuthDatabase.addressOf(settings.jdbcUrl()))
                    .username(settings.username())
                    .password(settings.password())
                    .maxPoolSize(settings.poolSize())
                    .connectionTimeoutMs(Math.max(250, settings.timeout().toMillis()))
                    .build();
        } catch (RuntimeException unreachable) {
            throw new StorageException(
                    "the Blysis database at " + AuthDatabase.shown(settings.jdbcUrl()) + " does not answer: "
                            + unreachable.getMessage(),
                    unreachable);
        }
        try {
            BlysisAccounts opened = new BlysisAccounts(
                    Objects.requireNonNull(accounts, "accounts"),
                    Objects.requireNonNull(own, "own"),
                    site,
                    new BlysisMembers(site),
                    settings,
                    Objects.requireNonNull(clock, "clock"));
            opened.members.check(settings.memberRole()).ifPresent(warn);
            return opened;
        } catch (RuntimeException unusable) {
            site.close();
            throw new StorageException(
                    "the Blysis database at " + AuthDatabase.shown(settings.jdbcUrl()) + " cannot be read: "
                            + unusable.getMessage(),
                    unusable);
        }
    }

    static BlysisAccounts over(
            AccountRepository accounts, Database own, Database site, BlysisSettings settings, Clock clock) {
        return new BlysisAccounts(
                Objects.requireNonNull(accounts, "accounts"),
                Objects.requireNonNull(own, "own"),
                null,
                new BlysisMembers(Objects.requireNonNull(site, "site")),
                Objects.requireNonNull(settings, "settings"),
                Objects.requireNonNull(clock, "clock"));
    }

    private static boolean mirrored(Account account) {
        return account.kind() == AccountKind.CRACKED && account.password() != null;
    }

    @Override
    public Optional<Account> findByName(PlayerName name) {
        Optional<Account> found = accounts.findByName(Objects.requireNonNull(name, "name"));
        if (found.isPresent()) {
            return found.map(this::withTheMembers);
        }
        return members.named(name)
                .member()
                .filter(BlysisMembers.Member::hasPassword)
                .flatMap(this::adopted);
    }

    @Override
    public Optional<Account> findById(UUID id) {
        return accounts.findById(Objects.requireNonNull(id, "id")).map(this::withTheMembers);
    }

    @Override
    public Optional<Account> findByPremiumId(UUID premiumId) {
        return accounts.findByPremiumId(Objects.requireNonNull(premiumId, "premiumId"))
                .map(this::withTheMembers);
    }

    private Optional<Account> adopted(BlysisMembers.Member member) {
        if (accountOf(member.id()).isPresent()) {
            return Optional.empty();
        }
        Optional<PlayerName> name = nameOf(member);
        String password = member.password();
        if (name.isEmpty() || password == null) {
            return Optional.empty();
        }
        Instant created = member.createdAt();
        Account made = new Account(
                        UuidScheme.offline(name.get()),
                        name.get(),
                        AccountKind.CRACKED,
                        null,
                        new PasswordHash(password),
                        created == null ? clock.instant() : created,
                        "",
                        null,
                        null)
                .asUnverified();
        return switch (accounts.insert(made)) {
            case Inserted inserted -> {
                link(made.id(), member.id());
                yield Optional.of(made);
            }
            case NameTaken taken -> accounts.findByName(taken.stored()).map(this::withTheMembers);
        };
    }

    private static Optional<PlayerName> nameOf(BlysisMembers.Member member) {
        try {
            return Optional.of(new PlayerName(member.username()));
        } catch (IllegalArgumentException notAName) {
            return Optional.empty();
        }
    }

    private Account withTheMembers(Account account) {
        if (!mirrored(account)) {
            return account;
        }
        Optional<BlysisMembers.Member> member = memberOf(account);
        if (member.isEmpty() || member.get().closed()) {
            return account;
        }
        String password = member.get().password();
        if (password == null || password.isEmpty()) {
            return new Account(
                    account.id(),
                    account.name(),
                    account.kind(),
                    account.premiumId(),
                    null,
                    account.registeredAt(),
                    account.registrationAddress(),
                    account.lastLoginAt(),
                    account.lastAddress(),
                    account.unverified());
        }
        return account.withPassword(new PasswordHash(password));
    }

    private Optional<BlysisMembers.Member> memberOf(Account account) {
        Optional<String> linked = linkOf(account.id());
        if (linked.isPresent()) {
            return members.byId(linked.get());
        }
        PasswordHash password = account.password();
        if (password == null) {
            return Optional.empty();
        }
        Optional<BlysisMembers.Member> same = members.named(account.name())
                .member()
                .filter(member -> password.encoded().equals(member.password()))
                .filter(member -> accountOf(member.id()).isEmpty());
        same.ifPresent(member -> link(account.id(), member.id()));
        return same;
    }

    @Override
    public Insert insert(Account account) {
        Objects.requireNonNull(account, "account");
        PasswordHash password = account.password();
        if (password == null || !mirrored(account)) {
            return accounts.insert(account);
        }
        BlysisMembers.Named named = members.named(account.name());
        if (named.taken()) {
            return new NameTaken(heldAs(named, account.name()));
        }
        Insert result = accounts.insert(account);
        if (!(result instanceof Inserted)) {
            return result;
        }
        Optional<String> member;
        try {
            member = members.add(account.name(), password, joining(account.name()), clock.instant());
        } catch (RuntimeException failed) {
            accounts.delete(account.id());
            throw failed;
        }
        if (member.isEmpty()) {
            accounts.delete(account.id());
            return new NameTaken(heldAs(members.named(account.name()), account.name()));
        }
        link(account.id(), member.get());
        return result;
    }

    private static PlayerName heldAs(BlysisMembers.Named named, PlayerName fallback) {
        return named.member().flatMap(BlysisAccounts::nameOf).orElse(fallback);
    }

    private BlysisMembers.Joining joining(PlayerName name) {
        return new BlysisMembers.Joining(
                settings.emailOf(name.value()), settings.locale(), settings.currency(), settings.memberRole());
    }

    private void becomeMember(Account account) {
        PasswordHash password = account.password();
        if (password == null || !mirrored(account) || linkOf(account.id()).isPresent()) {
            return;
        }
        BlysisMembers.Named named = members.named(account.name());
        if (named.taken()) {
            memberOf(account);
            return;
        }
        members.add(account.name(), password, joining(account.name()), clock.instant())
                .ifPresent(id -> link(account.id(), id));
    }

    @Override
    public void update(Account account) {
        accounts.update(Objects.requireNonNull(account, "account"));
        PasswordHash password = account.password();
        if (password == null || !mirrored(account)) {
            return;
        }
        Optional<BlysisMembers.Member> member = memberOf(account);
        if (member.isEmpty()) {
            becomeMember(account);
        } else if (!member.get().closed()
                && !password.encoded().equals(member.get().password())) {
            members.write(member.get().id(), password, clock.instant());
        }
    }

    @Override
    public void markVerified(UUID id) {
        accounts.markVerified(id);
    }

    @Override
    public void recordLogin(UUID id, Instant at, String address) {
        accounts.recordLogin(id, at, address);
        accounts.findById(id).ifPresent(this::becomeMember);
    }

    @Override
    public boolean replacePassword(UUID id, @Nullable PasswordHash expected, PasswordHash fresh) {
        Objects.requireNonNull(fresh, "fresh");
        Optional<Account> account =
                accounts.findById(Objects.requireNonNull(id, "id")).filter(BlysisAccounts::mirrored);
        Optional<BlysisMembers.Member> member = account.flatMap(this::memberOf);
        if (account.isEmpty() || member.isEmpty()) {
            boolean replaced = accounts.replacePassword(id, expected, fresh);
            if (replaced) {
                account.ifPresent(found -> becomeMember(found.withPassword(fresh)));
            }
            return replaced;
        }
        if (expected == null
                || member.get().closed()
                || !members.replace(member.get().id(), expected.encoded(), fresh, clock.instant())) {
            return false;
        }
        accounts.replacePassword(id, account.get().password(), fresh);
        return true;
    }

    @Override
    public int countRegisteredFrom(String address, Instant since) {
        return accounts.countRegisteredFrom(address, since);
    }

    @Override
    public Insert rename(UUID id, PlayerName to, Instant at) {
        Objects.requireNonNull(to, "to");
        Optional<Account> moving =
                accounts.findById(Objects.requireNonNull(id, "id")).filter(BlysisAccounts::mirrored);
        if (moving.isPresent()) {
            Optional<String> own = linkOf(id);
            BlysisMembers.Named named = members.named(to);
            boolean theirs = named.taken()
                    && (named.member().isEmpty() || !named.member().get().id().equals(own.orElse(null)));
            if (theirs) {
                return new NameTaken(heldAs(named, to));
            }
        }
        return accounts.rename(id, to, at);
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
        accounts.delete(id);
    }

    @Override
    public boolean deleteIfInactive(UUID id, Instant before) {
        return accounts.deleteIfInactive(id, before);
    }

    @Override
    public void moveId(UUID from, UUID to) {
        accounts.moveId(from, to);
    }

    @Override
    public boolean closed(UUID id) {
        Optional<String> linked = linkOf(Objects.requireNonNull(id, "id"));
        if (linked.isEmpty()) {
            return accounts.closed(id);
        }
        return members.byId(linked.get()).map(BlysisMembers.Member::closed).orElse(true);
    }

    @Override
    public void close() {
        if (site != null) {
            site.close();
        }
    }

    private Optional<String> linkOf(UUID account) {
        return own.transaction(tx -> tx.queryFirst(
                "SELECT member_id FROM uxmauth_blysis_link WHERE account_id = ?",
                statement -> statement.setString(1, account.toString()),
                row -> row.getString("member_id")));
    }

    private Optional<UUID> accountOf(String member) {
        return own.transaction(tx -> tx.queryFirst(
                "SELECT account_id FROM uxmauth_blysis_link WHERE member_id = ?",
                statement -> statement.setString(1, member),
                row -> UUID.fromString(row.getString("account_id"))));
    }

    private void link(UUID account, String member) {
        String id = account.toString();
        try {
            own.inTransaction(tx -> {
                int changed =
                        tx.update("UPDATE uxmauth_blysis_link SET member_id = ? WHERE account_id = ?", statement -> {
                            statement.setString(1, member);
                            statement.setString(2, id);
                        });
                if (changed == 0) {
                    tx.update("INSERT INTO uxmauth_blysis_link (account_id, member_id) VALUES (?, ?)", statement -> {
                        statement.setString(1, id);
                        statement.setString(2, member);
                    });
                }
            });
        } catch (StorageException clash) {
            if (!linkOf(account).filter(member::equals).isPresent()) {
                throw clash;
            }
        }
    }
}
