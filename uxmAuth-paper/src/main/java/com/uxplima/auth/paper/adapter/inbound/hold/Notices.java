package com.uxplima.auth.paper.adapter.inbound.hold;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import com.uxplima.auth.adapter.outbound.AuthSettings.Moment;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;

public final class Notices {

    public record Notice(MessageKey key, List<TagResolver> resolvers, Runnable read, Optional<Moment> moment) {
        public Notice {
            Objects.requireNonNull(key, "key");
            resolvers = List.copyOf(Objects.requireNonNull(resolvers, "resolvers"));
            Objects.requireNonNull(read, "read");
            Objects.requireNonNull(moment, "moment");
        }

        public Notice(MessageKey key, List<TagResolver> resolvers, Runnable read) {
            this(key, resolvers, read, Optional.empty());
        }
    }

    private record Pending(Notice notice, boolean afterLogin) {}

    private final Messages messages;
    private final MomentRunner moments;
    private final Map<UUID, List<Pending>> pending = new ConcurrentHashMap<>();

    public Notices(Messages messages) {
        this(messages, (player, moment) -> {});
    }

    public Notices(Messages messages, MomentRunner moments) {
        this.messages = Objects.requireNonNull(messages, "messages");
        this.moments = Objects.requireNonNull(moments, "moments");
    }

    public void whileWaiting(UUID id, Notice notice) {
        add(id, new Pending(notice, false));
    }

    public void onceIn(UUID id, Notice notice) {
        add(id, new Pending(notice, true));
    }

    public void deliver(Player player, boolean loggedIn) {
        Objects.requireNonNull(player, "player");
        List<Pending> due = new ArrayList<>();
        pending.computeIfPresent(player.getUniqueId(), (id, list) -> {
            List<Pending> left = new ArrayList<>();
            for (Pending each : list) {
                (loggedIn || !each.afterLogin() ? due : left).add(each);
            }
            return left.isEmpty() ? null : List.copyOf(left);
        });
        for (Pending each : due) {
            messages.send(player, each.notice().key(), each.notice().resolvers().toArray(TagResolver[]::new));
            each.notice().read().run();
            each.notice().moment().ifPresent(moment -> moments.fire(player, moment));
        }
    }

    public void forget(UUID id) {
        pending.remove(Objects.requireNonNull(id, "id"));
    }

    private void add(UUID id, Pending one) {
        Objects.requireNonNull(id, "id");
        pending.compute(id, (key, list) -> {
            List<Pending> next = list == null ? new ArrayList<>() : new ArrayList<>(list);
            next.add(one);
            return List.copyOf(next);
        });
    }
}
