package com.uxplima.auth.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.port.AuthEvents;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.hash.Hashing;
import com.uxplima.auth.domain.hash.PasswordHash;
import com.uxplima.auth.domain.hash.Verification;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.password.Password;
import com.uxplima.auth.domain.password.PasswordPolicy;
import com.uxplima.auth.domain.password.PasswordVerdict;
import com.uxplima.auth.domain.protection.AddressTally;
import com.uxplima.auth.domain.state.Attempts;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import org.jspecify.annotations.Nullable;

public final class LogIn {

    private static final long NO_OPENING = -1;

    @FunctionalInterface
    public interface Failures {
        Optional<Duration> failed(String address, String host);
    }

    public interface Captcha {
        Captcha NONE = new Captcha() {
            @Override
            public boolean blocks(UUID connection, PlayerName name) {
                return false;
            }

            @Override
            public void failed(PlayerName name) {}

            @Override
            public void passed(PlayerName name) {}
        };

        boolean blocks(UUID connection, PlayerName name);

        void failed(PlayerName name);

        void passed(PlayerName name);
    }

    public interface Lockout {
        Lockout NONE = new Lockout() {
            @Override
            public Try take(Account account, String address, String host) {
                return take(account.id());
            }

            @Override
            public Try take(UUID account) {
                return new Try.Taken(account, AddressTally.clean(), AddressTally.clean(), Instant.EPOCH);
            }

            @Override
            public void right(Try.Taken taken) {}

            @Override
            public void passed(UUID account) {}
        };

        sealed interface Try {
            record Refused(Duration left) implements Try {
                public Refused {
                    Objects.requireNonNull(left, "left");
                }
            }

            record Taken(UUID account, AddressTally before, AddressTally after, Instant at) implements Try {
                public Taken {
                    Objects.requireNonNull(account, "account");
                    Objects.requireNonNull(before, "before");
                    Objects.requireNonNull(after, "after");
                    Objects.requireNonNull(at, "at");
                }

                public Optional<Duration> locks() {
                    return after.bannedAt(at) && !before.bannedAt(at)
                            ? Optional.of(after.leftAt(at))
                            : Optional.empty();
                }
            }
        }

        Try take(Account account, String address, String host);

        Try take(UUID account);

        void right(Try.Taken taken);

        void passed(UUID account);
    }

    private final AccountRepository accounts;
    private final Hashing hashing;
    private final HashingLane lane;
    private final Sessions sessions;
    private final Clock clock;
    private final Failures failures;
    private final Supplier<PasswordPolicy> policy;
    private final Captcha captcha;
    private final SecondStep secondStep;
    private final AuthEvents events;
    private final Lockout lockout;

    public LogIn(AccountRepository accounts, Hashing hashing, HashingLane lane, Sessions sessions, Clock clock) {
        this(accounts, hashing, lane, sessions, clock, (address, host) -> Optional.empty());
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures) {
        this(accounts, hashing, lane, sessions, clock, failures, () -> PasswordPolicy.ANY);
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures,
            Supplier<PasswordPolicy> policy) {
        this(accounts, hashing, lane, sessions, clock, failures, policy, Captcha.NONE);
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures,
            Supplier<PasswordPolicy> policy,
            Captcha captcha) {
        this(accounts, hashing, lane, sessions, clock, failures, policy, captcha, SecondStep.NONE);
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures,
            Supplier<PasswordPolicy> policy,
            Captcha captcha,
            SecondStep secondStep) {
        this(accounts, hashing, lane, sessions, clock, failures, policy, captcha, secondStep, AuthEvents.NONE);
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures,
            Supplier<PasswordPolicy> policy,
            Captcha captcha,
            SecondStep secondStep,
            AuthEvents events) {
        this(accounts, hashing, lane, sessions, clock, failures, policy, captcha, secondStep, events, Lockout.NONE);
    }

    public LogIn(
            AccountRepository accounts,
            Hashing hashing,
            HashingLane lane,
            Sessions sessions,
            Clock clock,
            Failures failures,
            Supplier<PasswordPolicy> policy,
            Captcha captcha,
            SecondStep secondStep,
            AuthEvents events,
            Lockout lockout) {
        this.lockout = Objects.requireNonNull(lockout, "lockout");
        this.events = Objects.requireNonNull(events, "events");
        this.accounts = Objects.requireNonNull(accounts, "accounts");
        this.hashing = Objects.requireNonNull(hashing, "hashing");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.clock = Objects.requireNonNull(clock, "clock");
        this.failures = Objects.requireNonNull(failures, "failures");
        this.policy = Objects.requireNonNull(policy, "policy");
        this.captcha = Objects.requireNonNull(captcha, "captcha");
        this.secondStep = Objects.requireNonNull(secondStep, "secondStep");
    }

    public CompletableFuture<LoginResult> run(UUID connection, Password password, String address) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(address, "address");
        return Wiping.after(() -> attempt(connection, NO_OPENING, password, address), password);
    }

    public CompletableFuture<LoginResult> run(UUID connection, long opening, Password password, String address) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(password, "password");
        Objects.requireNonNull(address, "address");
        return Wiping.after(() -> attempt(connection, opening, password, address), password);
    }

    private CompletableFuture<LoginResult> attempt(UUID connection, long opening, Password password, String address) {
        Sessions.Held held = sessions.held(connection)
                .filter(found -> opening == NO_OPENING || found.generation() == opening)
                .orElse(null);
        if (held == null) {
            return CompletableFuture.completedFuture(new LoginResult.Gone());
        }
        if (!(held.state() instanceof AuthState.Registered waiting)
                || waiting.attempts().exhausted()) {
            return CompletableFuture.completedFuture(refusal(held.state()));
        }
        if (captcha.blocks(connection, waiting.account().name())) {
            return CompletableFuture.completedFuture(new LoginResult.CaptchaNeeded());
        }
        return lane.submit(() -> events.beforeLogin(connection)
                .<LoginResult>map(LoginResult.Refused::new)
                .orElseGet(() -> spendAndCheck(connection, held, password, address)));
    }

    private LoginResult spendAndCheck(UUID connection, Sessions.Held held, Password password, String address) {
        Lockout.Try.Taken taken;
        if (held.state() instanceof AuthState.Registered waiting) {
            switch (lockout.take(waiting.account(), address, held.host())) {
                case Lockout.Try.Refused refused -> {
                    return new LoginResult.Locked(refused.left());
                }
                case Lockout.Try.Taken took -> taken = took;
            }
        } else {
            return refusal(held.state());
        }
        AtomicReference<AuthState.Registered> reserved = new AtomicReference<>();
        AuthState after = sessions.update(connection, held.generation(), current -> spend(current, reserved))
                .orElse(null);
        AuthState.Registered spent = reserved.get();
        if (spent == null) {
            lockout.right(taken);
            return refusal(after);
        }
        LoginResult result = check(connection, held, spent, password, address, taken);
        if (!(result instanceof LoginResult.Wrong
                || result instanceof LoginResult.TooManyAttempts
                || result instanceof LoginResult.Banned
                || result instanceof LoginResult.Locked)) {
            settle(result, taken);
        }
        return result;
    }

    private void settle(LoginResult result, Lockout.Try.Taken taken) {
        if (result instanceof LoginResult.LoggedIn || result instanceof LoginResult.MustReplace) {
            lockout.passed(taken.account());
        } else {
            lockout.right(taken);
        }
    }

    private static AuthState spend(AuthState current, AtomicReference<AuthState.Registered> reserved) {
        if (current instanceof AuthState.Registered waiting
                && !waiting.attempts().exhausted()) {
            AuthState.Registered spent = new AuthState.Registered(
                    waiting.account(), waiting.attempts().failed());
            reserved.set(spent);
            return spent;
        }
        return current;
    }

    private static LoginResult refusal(@Nullable AuthState after) {
        return switch (after) {
            case null -> new LoginResult.Gone();
            case AuthState.Unregistered unregistered -> new LoginResult.NotRegistered();
            case AuthState.Authenticated authenticated -> new LoginResult.AlreadyLoggedIn();
            case AuthState.SettingUp held -> new LoginResult.AlreadyLoggedIn();
            case AuthState.Replacing replacing -> new LoginResult.MustReplace(replacing.why());
            case AuthState.Registered waiting -> new LoginResult.TooManyAttempts();
            case AuthState.SecondFactor waiting -> new LoginResult.CodeNeeded();
        };
    }

    private LoginResult check(
            UUID connection,
            Sessions.Held held,
            AuthState.Registered spent,
            Password password,
            String address,
            Lockout.Try.Taken taken) {
        long generation = held.generation();
        if (!sessions.isOpen(connection, generation)) {
            return new LoginResult.Gone();
        }
        if (policy.get().refusesAtLogin(password)) {
            captcha.failed(spent.account().name());
            return wrongAnswer(connection, spent.attempts(), address, held.host(), taken);
        }
        Account current = accounts.findById(spent.account().id()).orElse(null);
        PasswordHash stored = current == null ? null : current.password();
        if (current == null || stored == null) {
            return new LoginResult.NotRegistered();
        }
        Verification verified = hashing.verify(password, stored);
        if (!(verified instanceof Verification.Wrong) && accounts.closed(current.id())) {
            return new LoginResult.Closed();
        }
        return switch (verified) {
            case Verification.Wrong wrong -> {
                captcha.failed(current.name());
                yield wrongAnswer(connection, spent.attempts(), address, held.host(), taken);
            }
            case Verification.Right right -> logIn(connection, generation, current, address, password);
            case Verification.RightButRehash rehash -> {
                Account account = accounts.replacePassword(current.id(), stored, rehash.fresh())
                        ? current.withPassword(rehash.fresh())
                        : current;
                yield logIn(connection, generation, account, address, password);
            }
        };
    }

    private LoginResult wrongAnswer(
            UUID connection, Attempts afterThisOne, String address, String host, Lockout.Try.Taken taken) {
        events.wrongPassword(connection, afterThisOne.left());
        Optional<Duration> banned = failures.failed(address, host);
        if (banned.isPresent()) {
            return new LoginResult.Banned(banned.get());
        }
        Optional<Duration> locked = taken.locks();
        if (locked.isPresent()) {
            return new LoginResult.Locked(locked.get());
        }
        return afterThisOne.exhausted()
                ? new LoginResult.TooManyAttempts()
                : new LoginResult.Wrong(afterThisOne.left());
    }

    private LoginResult logIn(UUID connection, long generation, Account account, String address, Password password) {
        if (!sessions.isOpen(connection, generation)) {
            return new LoginResult.Gone();
        }
        captcha.passed(account.name());
        PasswordVerdict today = policy.get().check(password);
        PasswordVerdict weak = today instanceof PasswordVerdict.Accepted ? null : today;
        if (secondStep.asks(account, AuthMethod.PASSWORD)) {
            AuthState waiting = secondStep.after(account, AuthMethod.PASSWORD, weak);
            return sessions.update(
                            connection, generation, state -> state instanceof AuthState.Registered ? waiting : state)
                    .<LoginResult>map(state -> new LoginResult.CodeNeeded())
                    .orElseGet(LoginResult.Gone::new);
        }
        Instant now = clock.instant();
        accounts.recordLogin(account.id(), now, address);
        Account updated = account.loggedIn(now, address);
        AuthState next = weak == null
                ? new AuthState.Authenticated(updated, AuthMethod.PASSWORD)
                : new AuthState.Replacing(updated, weak);
        LoginResult answer = weak == null ? new LoginResult.LoggedIn(updated) : new LoginResult.MustReplace(weak);
        return sessions.update(connection, generation, state -> state instanceof AuthState.Registered ? next : state)
                .map(state -> answer)
                .orElseGet(LoginResult.Gone::new);
    }
}
