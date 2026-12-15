package com.uxplima.auth.paper.adapter.inbound.factor;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.adapter.outbound.TimeWords;
import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.application.factor.SetUpTotp;
import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.account.Account;
import com.uxplima.auth.domain.factor.BackupCodes;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.command.Addresses;
import com.uxplima.auth.paper.adapter.inbound.command.Replies;
import com.uxplima.auth.paper.adapter.inbound.hold.MomentRunner;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.Messages;

public final class FactorSetup {

    public interface Hand {
        Hand NONE = new Hand() {
            @Override
            public boolean give(Player player, String link) {
                return false;
            }

            @Override
            public void take(Player player) {}
        };

        boolean give(Player player, String link);

        void take(Player player);
    }

    public interface Form {
        Form NONE = new Form() {
            @Override
            public void show(Player player, String key, int digits, Consumer<String> answer) {}

            @Override
            public void codes(Player player, List<String> codes) {}
        };

        void show(Player player, String key, int digits, Consumer<String> answer);

        void codes(Player player, List<String> codes);
    }

    private final SetUpTotp setUp;
    private final Sessions sessions;
    private final OwedSetups owed;
    private final Supplier<SetUpTotp.Settings> settings;
    private final Hand hand;
    private final Form form;
    private final Predicate<UUID> bedrock;
    private final HashingLane lane;
    private final Replies replies;
    private final MomentRunner moments;
    private final Messages messages;
    private final TimeWords times;

    public FactorSetup(
            SetUpTotp setUp,
            Sessions sessions,
            OwedSetups owed,
            Supplier<SetUpTotp.Settings> settings,
            Hand hand,
            Form form,
            Predicate<UUID> bedrock,
            HashingLane lane,
            Replies replies,
            MomentRunner moments,
            Messages messages) {
        this.setUp = Objects.requireNonNull(setUp, "setUp");
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.owed = Objects.requireNonNull(owed, "owed");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.hand = Objects.requireNonNull(hand, "hand");
        this.form = Objects.requireNonNull(form, "form");
        this.bedrock = Objects.requireNonNull(bedrock, "bedrock");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.replies = Objects.requireNonNull(replies, "replies");
        this.moments = Objects.requireNonNull(moments, "moments");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.times = new TimeWords(messages);
    }

    public void usage(Player player) {
        messages.send(Objects.requireNonNull(player, "player"), Keys.FACTOR_USAGE);
    }

    public CompletableFuture<Void> setup(Player player) {
        Objects.requireNonNull(player, "player");
        if (sessions.state(player.getUniqueId()).orElse(null) instanceof AuthState.Authenticated in
                && in.method().remembered()) {
            messages.send(player, Keys.FACTOR_PASSWORD_FIRST);
            return done();
        }
        Optional<Account> account = account(player);
        if (account.isEmpty()) {
            return done();
        }
        Account in = account.get();
        return replies.on(
                player, lane.submit(() -> setUp.start(in.id(), in.name())), outcome -> answer(player, outcome));
    }

    public CompletableFuture<Void> confirm(Player player, String code) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(code, "code");
        if (code.isEmpty()) {
            usage(player);
            return done();
        }
        Optional<Account> account = account(player);
        if (account.isEmpty()) {
            return done();
        }
        UUID id = account.get().id();
        return replies.on(player, lane.submit(() -> setUp.confirm(id, code)), outcome -> answer(player, outcome));
    }

    public CompletableFuture<Void> off(Player player, String code) {
        return proven(player, code, setUp::off);
    }

    public CompletableFuture<Void> backup(Player player, String code) {
        return proven(player, code, setUp::backup);
    }

    @FunctionalInterface
    private interface Proof {
        SetUpTotp.Outcome run(UUID account, String code, String address, String host);
    }

    private CompletableFuture<Void> proven(Player player, String code, Proof proof) {
        Objects.requireNonNull(player, "player");
        Objects.requireNonNull(code, "code");
        if (code.isEmpty()) {
            usage(player);
            return done();
        }
        Optional<Account> account = account(player);
        if (account.isEmpty()) {
            return done();
        }
        UUID id = account.get().id();
        String address = Addresses.of(player);
        String host =
                sessions.held(player.getUniqueId()).map(Sessions.Held::host).orElse("");
        return replies.on(
                player, lane.submit(() -> proof.run(id, code, address, host)), outcome -> answer(player, outcome));
    }

    public void left(Player player) {
        Objects.requireNonNull(player, "player");
        owed.forget(player.getUniqueId());
        account(player, false).ifPresent(account -> setUp.forget(account.id()));
        hand.take(player);
    }

    private void answer(Player player, SetUpTotp.Outcome outcome) {
        switch (outcome) {
            case SetUpTotp.Outcome.Started started -> started(player, started);
            case SetUpTotp.Outcome.On on -> {
                hand.take(player);
                messages.send(player, Keys.FACTOR_ON);
                codes(player, on.backupCodes());
                owed.release(player);
            }
            case SetUpTotp.Outcome.NewCodes fresh -> codes(player, fresh.codes());
            case SetUpTotp.Outcome.Off off -> messages.send(player, Keys.FACTOR_OFF);
            case SetUpTotp.Outcome.Wrong wrong -> messages.send(player, Keys.FACTOR_WRONG);
            case SetUpTotp.Outcome.Banned banned -> {
                moments.fire(player, AuthSettings.Moment.BANNED);
                player.kick(messages.render(player, Keys.KICK_BANNED, times.placeholder(player, banned.time())));
            }
            case SetUpTotp.Outcome.NothingStarted nothing -> {
                hand.take(player);
                messages.send(player, Keys.FACTOR_NOTHING_STARTED);
            }
            case SetUpTotp.Outcome.AlreadyOn already -> messages.send(player, Keys.FACTOR_ALREADY_ON);
            case SetUpTotp.Outcome.NotOn notOn -> messages.send(player, Keys.FACTOR_NOT_ON);
        }
    }

    private void started(Player player, SetUpTotp.Outcome.Started started) {
        String key = started.secret().base32();
        messages.send(player, Keys.FACTOR_SECRET, Text.component("secret", copied(key)));
        messages.send(player, Keys.FACTOR_LINK, Text.component("link", copied(started.link())));
        messages.send(player, hand.give(player, started.link()) ? Keys.FACTOR_MAP : Keys.FACTOR_NO_ROOM);
        SetUpTotp.Settings now = settings.get();
        messages.send(
                player,
                Keys.FACTOR_CONFIRM,
                Text.placeholder("minutes", String.valueOf(now.setupTime().toMinutes())));
        if (bedrock.test(player.getUniqueId())) {
            form.show(player, key, now.totp().digits(), code -> {
                CompletableFuture<Void> unused = confirm(player, code);
            });
        }
    }

    private void codes(Player player, List<String> codes) {
        List<String> shown = codes.stream().map(BackupCodes::shown).toList();
        messages.send(player, Keys.FACTOR_BACKUP_CODES, Text.component("codes", copied(String.join(" ", shown))));
        if (bedrock.test(player.getUniqueId())) {
            form.codes(player, shown);
        }
    }

    private static Component copied(String text) {
        return Component.text(text).clickEvent(ClickEvent.copyToClipboard(text));
    }

    private Optional<Account> account(Player player) {
        return account(player, true);
    }

    private Optional<Account> account(Player player, boolean tell) {
        AuthState state = sessions.state(player.getUniqueId()).orElse(null);
        if (state instanceof AuthState.Authenticated in) {
            return Optional.of(in.account());
        }
        if (state instanceof AuthState.SettingUp held) {
            return Optional.of(held.account());
        }
        if (tell) {
            messages.send(player, Keys.FACTOR_LOG_IN_FIRST);
        }
        return Optional.empty();
    }

    private static CompletableFuture<Void> done() {
        return CompletableFuture.completedFuture(null);
    }
}
