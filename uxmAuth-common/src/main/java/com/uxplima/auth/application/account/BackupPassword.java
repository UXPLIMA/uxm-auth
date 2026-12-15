package com.uxplima.auth.application.account;

import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.password.CharClass;
import com.uxplima.auth.domain.password.Password;
import com.uxplima.auth.domain.password.PasswordPolicy;
import com.uxplima.auth.domain.password.PasswordVerdict;

public final class BackupPassword {

    private static final String PLAIN = "abcdefghijkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ23456789";

    private static final String SYMBOLS = "-_.!#%+=";
    private static final int LENGTH = 12;
    private static final int TRIES = 64;

    private final AccountRepository accounts;
    private final Hashing hashing;
    private final Supplier<PasswordPolicy> policy;
    private final BooleanSupplier on;
    private final RandomGenerator random;

    public BackupPassword(
            AccountRepository accounts,
            Hashing hashing,
            Supplier<PasswordPolicy> policy,
            BooleanSupplier on,
            RandomGenerator random) {
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.on = Objects.requireNonNull(on, "on");
        this.random = Objects.requireNonNull(random, "random");
    }

    public Optional<String> issue(UUID account) {
        Objects.requireNonNull(account, "account");
        Optional<Account> found = accounts.findById(account)
                .filter(premium -> premium.kind() == AccountKind.PREMIUM && premium.password() == null);
        if (!on.getAsBoolean() || found.isEmpty()) {
            return Optional.empty();
        }
        Optional<String> made = made(policy.get());
        if (made.isEmpty()) {
            return Optional.empty();
        }
        try (Password password = Password.of(made.get())) {
            return accounts.replacePassword(account, null, hashing.hash(password)) ? made : Optional.empty();
        }
    }

    private Optional<String> made(PasswordPolicy rules) {
        String alphabet = rules.required().contains(CharClass.SYMBOL) ? PLAIN + SYMBOLS : PLAIN;
        int length = Math.min(Math.max(LENGTH, rules.minLength()), rules.maxLength());
        for (int attempt = 0; attempt < TRIES; attempt++) {
            StringBuilder text = new StringBuilder(length);
            for (int i = 0; i < length; i++) {
                text.append(alphabet.charAt(random.nextInt(alphabet.length())));
            }
            try (Password candidate = Password.of(text.toString())) {
                if (rules.check(candidate) instanceof PasswordVerdict.Accepted) {
                    return Optional.of(text.toString());
                }
            }
        }
        return Optional.empty();
    }
}
