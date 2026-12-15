package com.uxplima.auth.application.staff;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.Emails;
import com.uxplima.auth.application.port.Factors;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.name.PlayerName;

public final class FactorOff {

    public enum Off {
        OFF,
        NONE,
        UNKNOWN
    }

    private final AccountRepository accounts;
    private final Factors factors;
    private final Emails emails;

    public FactorOff(AccountRepository accounts, Factors factors, Emails emails) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.factors = Objects.requireNonNull(factors, "factors");
        this.emails = Objects.requireNonNull(emails, "emails");
    }

    public Off off(PlayerName name) {
        Optional<Account> account = accounts.findByName(Objects.requireNonNull(name, "name"));
        if (account.isEmpty()) {
            return Off.UNKNOWN;
        }
        UUID id = account.get().id();
        boolean had = factors.app(id).isPresent() || !factors.backupCodes(id).isEmpty() || emails.mailsLoginCode(id);
        factors.removeApp(id);
        factors.setBackupCodes(id, java.util.List.of());
        emails.setMailsLoginCode(id, false);
        return had ? Off.OFF : Off.NONE;
    }
}
