package com.uxplima.auth.velocity.adapter.inbound;

import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicBoolean;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;

import com.uxplima.auth.application.protection.Remember;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.network.Claim;
import com.uxplima.auth.domain.protection.CaptchaPicture;
import com.uxplima.auth.domain.state.AuthMethod;

public final class LimboVisit {

    public interface Exit {

        void tell(Component text);

        void release();

        void sendAway(Component reason);

        void draw(CaptchaPicture picture);
    }

    public interface Reach {

        Reach NONE = new Reach() {
            @Override
            public void arrived(UUID id, LimboVisit visit) {}

            @Override
            public void left(UUID id, LimboVisit visit) {}

            @Override
            public CompletableFuture<Boolean> admit(UUID id, String address) {
                return CompletableFuture.completedFuture(false);
            }
        };

        void arrived(UUID id, LimboVisit visit);

        void left(UUID id, LimboVisit visit);

        CompletableFuture<Boolean> admit(UUID id, String address);
    }

    private static final Claim.Waiting NOTHING = new Claim.Waiting(false, false, false);

    private static final long NO_OPENING = 0;

    private final LimboLogin login;
    private final ProxySessions sessions;
    private final Remember remember;
    private final UUID id;
    private final PlayerName name;
    private final String address;
    private final String host;
    private final Audience reader;
    private final Exit exit;
    private final Reach reach;
    private final Runnable freed;
    private final AtomicBoolean over = new AtomicBoolean();
    private final AtomicBoolean released = new AtomicBoolean();

    private volatile long opening = NO_OPENING;

    public LimboVisit(
            LimboLogin login,
            ProxySessions sessions,
            Remember remember,
            UUID id,
            PlayerName name,
            String address,
            String host,
            Audience reader,
            Exit exit,
            Reach reach,
            Runnable freed) {
        this.freed = Objects.requireNonNull(freed, "freed");
        this.login = Objects.requireNonNull(login, "login");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.remember = Objects.requireNonNull(remember, "remember");
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.address = Objects.requireNonNull(address, "address");
        this.host = Objects.requireNonNull(host, "host");
        this.reader = Objects.requireNonNull(reader, "reader");
        this.exit = Objects.requireNonNull(exit, "exit");
        this.reach = Objects.requireNonNull(reach, "reach");
    }

    public void arrive() {
        LimboLogin.Opened opened =
                login.arrive(reader, id, name, sessions.door(id).orElse(NOTHING), host, sessions.passed(id));
        opening = opened.opening();
        reach.arrived(id, this);
        opened.said().forEach(exit::tell);
        login.standing(reader, id).ifPresent(this::answer);
    }

    boolean over() {
        return over.get();
    }

    public void remind() {
        if (!over.get()) {
            exit.tell(login.reminder(reader, id));
        }
    }

    public boolean registered() {
        return login.registered(id);
    }

    public CompletableFuture<Void> said(String line) {
        Objects.requireNonNull(line, "line");
        long mine = opening;
        if (mine == NO_OPENING) {
            return CompletableFuture.completedFuture(null);
        }
        return login.say(reader, id, mine, name, line, address).thenAccept(this::answer);
    }

    public void timeUp(Component reason) {
        Objects.requireNonNull(reason, "reason");
        if (over.compareAndSet(false, true)) {
            login.leave(id, opening);
            exit.sendAway(reason);
        }
    }

    public void left() {
        over.set(true);
        login.leave(id, opening);
        reach.left(id, this);
        if (!released.get()) {
            freed.run();
        }
    }

    public CompletableFuture<Void> letIn() {
        if (over.get()) {
            return CompletableFuture.completedFuture(null);
        }
        return reach.admit(id, address).thenAccept(in -> {
            if (in) {
                exit.tell(login.letIn(reader));
                answer(new LimboLogin.Outcome.In(AuthMethod.FORCED));
            }
        });
    }

    private void answer(LimboLogin.Outcome outcome) {
        switch (outcome) {
            case LimboLogin.Outcome.Stay stay -> exit.tell(stay.said());
            case LimboLogin.Outcome.Captcha captcha -> {
                exit.tell(captcha.said());
                exit.draw(captcha.picture());
            }
            case LimboLogin.Outcome.In in -> {
                if (over.compareAndSet(false, true)) {
                    released.set(true);
                    boolean vouched = sessions.passed(id)
                            .filter(AuthMethod.FORCED::equals)
                            .isPresent();
                    sessions.loggedIn(id, in.method());
                    if (!vouched) {
                        remember.loggedIn(id, address, host);
                    }
                    login.leave(id, opening);
                    exit.release();
                }
            }
            case LimboLogin.Outcome.Out out -> {
                if (over.compareAndSet(false, true)) {
                    login.leave(id, opening);
                    exit.sendAway(out.reason());
                }
            }
        }
    }
}
