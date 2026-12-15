package com.uxplima.auth.paper.adapter.inbound.listener;

import java.net.InetSocketAddress;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Supplier;

import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import io.papermc.paper.connection.PlayerConnection;

import net.kyori.adventure.text.Component;

import com.destroystokyo.paper.profile.PlayerProfile;
import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.adapter.outbound.DoorWords;
import com.uxplima.auth.application.ReadTheName;
import com.uxplima.auth.application.factor.SecondStep;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.application.protection.Admission;
import com.uxplima.auth.domain.name.NameVerdict;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.DomainMark;
import com.uxplima.auth.domain.premium.UuidScheme;
import com.uxplima.auth.domain.state.AuthMethod;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.paper.adapter.inbound.hold.Notices;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.Messages;
import org.jspecify.annotations.Nullable;

public final class Arrivals {

    public sealed interface Arrival {

        record Opens(
                UUID id, AuthState state, @Nullable PlayerProfile profile, List<Notice> notices, Optional<String> visit)
                implements Arrival {
            public Opens {
                Objects.requireNonNull(id, "id");
                Objects.requireNonNull(state, "state");
                notices = List.copyOf(Objects.requireNonNull(notices, "notices"));
                Objects.requireNonNull(visit, "visit");
            }

            public Opens(UUID id, AuthState state, @Nullable PlayerProfile profile, List<Notice> notices) {
                this(id, state, profile, notices, Optional.empty());
            }
        }

        record Refused(Component reason) implements Arrival {
            public Refused {
                Objects.requireNonNull(reason, "reason");
            }
        }
    }

    @FunctionalInterface
    public interface Resume {
        boolean resumes(UUID account, String address, String host);
    }

    public record Notice(Notices.Notice notice, boolean afterLogin) {
        public Notice {
            Objects.requireNonNull(notice, "notice");
        }
    }

    private final ReadTheName names;
    private final BedrockAdmission bedrock;
    private final HelloAtTheDoor hellos;
    private final DoorWords words;
    private final Scheduler scheduler;
    private final BiFunction<UUID, String, PlayerProfile> profiles;
    private final Supplier<DomainMark> mark;
    private final UuidScheme scheme;
    private final NetworkDoor network;
    private final AddressRules rules;
    private final Resume resume;
    private final SecondStep secondStep;

    public Arrivals(
            ReadTheName names,
            BedrockAdmission bedrock,
            HelloAtTheDoor hellos,
            Messages messages,
            Scheduler scheduler,
            BiFunction<UUID, String, PlayerProfile> profiles,
            Supplier<DomainMark> mark,
            UuidScheme scheme,
            NetworkDoor network,
            AddressRules rules,
            Resume resume) {
        this(
                names,
                bedrock,
                hellos,
                messages,
                scheduler,
                profiles,
                mark,
                scheme,
                network,
                rules,
                resume,
                SecondStep.NONE);
    }

    public Arrivals(
            ReadTheName names,
            BedrockAdmission bedrock,
            HelloAtTheDoor hellos,
            Messages messages,
            Scheduler scheduler,
            BiFunction<UUID, String, PlayerProfile> profiles,
            Supplier<DomainMark> mark,
            UuidScheme scheme,
            NetworkDoor network,
            AddressRules rules,
            Resume resume,
            SecondStep secondStep) {
        this.names = Objects.requireNonNull(names, "names");
        this.bedrock = Objects.requireNonNull(bedrock, "bedrock");
        this.hellos = Objects.requireNonNull(hellos, "hellos");
        this.words = new DoorWords(Objects.requireNonNull(messages, "messages"));
        this.scheduler = Objects.requireNonNull(scheduler, "scheduler");
        this.profiles = Objects.requireNonNull(profiles, "profiles");
        this.mark = Objects.requireNonNull(mark, "mark");
        this.scheme = Objects.requireNonNull(scheme, "scheme");
        this.network = Objects.requireNonNull(network, "network");
        this.rules = Objects.requireNonNull(rules, "rules");
        this.resume = Objects.requireNonNull(resume, "resume");
        this.secondStep = Objects.requireNonNull(secondStep, "secondStep");
    }

    public Arrival arrive(AsyncPlayerPreLoginEvent event) {
        Objects.requireNonNull(event, "event");
        NetworkDoor.Reading vouched = network.read(event);
        Optional<Admission.Refused> ruled = vouched instanceof NetworkDoor.Reading.None
                ? rules.atPreLogin(
                        clientAddress(event),
                        new Admission.Arrival(event.getAddress().getHostAddress(), event.getHostname()))
                : Optional.empty();
        if (ruled.isPresent()) {
            return new Arrival.Refused(words.admission(ruled.get()));
        }
        if (bedrock.vouches(event.getUniqueId()) && hellos.bedrockConnection(clientAddress(event))) {
            return bedrockArrival(event);
        }
        return vouched(event, vouched);
    }

    private Arrival vouched(AsyncPlayerPreLoginEvent event, NetworkDoor.Reading vouched) {
        UUID id = event.getUniqueId();
        return switch (vouched) {
            case NetworkDoor.Reading.None none -> alone(event);
            case NetworkDoor.Reading.LoggedIn in ->
                new Arrival.Opens(
                        id,
                        new AuthState.Authenticated(in.account(), in.method()),
                        null,
                        List.of(),
                        Optional.of(in.visit()));
            case NetworkDoor.Reading.Code code ->
                new Arrival.Opens(
                        id,
                        secondStep.awaiting(code.account(), code.method()),
                        null,
                        List.of(),
                        Optional.of(code.visit()));
            case NetworkDoor.Reading.Waiting waiting ->
                usualArrival(
                        event,
                        new HelloAtTheDoor.Reading.Usual(
                                waiting.flags().unverified(),
                                waiting.flags().explain(),
                                waiting.flags().marked()),
                        Optional.of(waiting.visit()));
            case NetworkDoor.Reading.Refused refused -> new Arrival.Refused(words.network());
        };
    }

    private Arrival alone(AsyncPlayerPreLoginEvent event) {
        return switch (hellos.read(event.getName(), event.getUniqueId(), clientAddress(event))) {
            case HelloAtTheDoor.Reading.Refused refused ->
                new Arrival.Refused(words.refusal(refused.why(), refused.movedTo()));
            case HelloAtTheDoor.Reading.Premium premium -> premiumArrival(event, premium.state());
            case HelloAtTheDoor.Reading.Usual usual -> usualArrival(event, usual, Optional.empty());
        };
    }

    public AuthState waiting(PlayerName name) {
        return names.waiting(name);
    }

    private Arrival bedrockArrival(AsyncPlayerPreLoginEvent event) {
        Optional<NameVerdict> blocked = names.readBedrock(event.getName());
        if (blocked.isPresent()) {
            return new Arrival.Refused(words.name(blocked.get()));
        }
        PlayerName name = new PlayerName(event.getName());
        AuthState state = bedrock.admit(
                        event.getUniqueId(), name, event.getAddress().getHostAddress())
                .map(this::stepped)
                .orElseGet(() -> names.waiting(name));
        return new Arrival.Opens(event.getUniqueId(), state, null, List.of());
    }

    private Arrival premiumArrival(AsyncPlayerPreLoginEvent event, AuthState.Authenticated state) {
        UUID playAs = state.account().id();
        PlayerProfile profile = null;
        if (!playAs.equals(event.getUniqueId())) {
            profile = profiles.apply(playAs, event.getName());
            profile.setProperties(event.getPlayerProfile().getProperties());
        }
        return new Arrival.Opens(playAs, stepped(state), profile, List.of());
    }

    private AuthState stepped(AuthState state) {
        return state instanceof AuthState.Authenticated in ? secondStep.after(in.account(), in.method(), null) : state;
    }

    private Arrival usualArrival(
            AsyncPlayerPreLoginEvent event, HelloAtTheDoor.Reading.Usual usual, Optional<String> visit) {
        boolean networked = visit.isPresent();
        Optional<String> typed =
                networked && usual.marked() ? mark.get().unmark(event.getName()) : Optional.of(event.getName());
        if (typed.isEmpty()) {
            return new Arrival.Refused(words.network());
        }
        ReadTheName.Reading reading =
                usual.marked() ? names.readMarked(typed.get(), mark.get()) : names.read(typed.get());
        if (reading instanceof ReadTheName.Reading.Refused refused) {
            return new Arrival.Refused(words.name(refused.verdict()));
        }
        AuthState state = ((ReadTheName.Reading.Opens) reading).state();
        if (usual.unverified() && state instanceof AuthState.Unregistered unregistered) {
            state = new AuthState.Unregistered(unregistered.name(), true);
        }
        if (!networked
                && state instanceof AuthState.Registered registered
                && resume.resumes(
                        registered.account().id(), event.getAddress().getHostAddress(), event.getHostname())) {
            state = secondStep.after(registered.account(), AuthMethod.SESSION, null);
        }
        return played(event, state, notices(usual, state), visit);
    }

    private List<Notice> notices(HelloAtTheDoor.Reading.Usual usual, AuthState state) {
        List<Notice> notices = new java.util.ArrayList<>();
        if (usual.explain()) {
            notices.add(new Notice(new Notices.Notice(Keys.LOGIN_HANDSHAKE_FAILED, List.of(), () -> {}), false));
        }
        if (state instanceof AuthState.Registered registered) {
            UUID account = registered.account().id();
            hellos.untoldMove(account)
                    .ifPresent(move -> notices.add(new Notice(
                            new Notices.Notice(
                                    Keys.LOGIN_RENAMED,
                                    List.of(
                                            Text.placeholder("old", move.from().value()),
                                            Text.placeholder("new", move.to().value())),
                                    () -> scheduler.async(() -> hellos.toldMove(account)),
                                    Optional.of(AuthSettings.Moment.CONFLICT)),
                            true)));
        }
        return notices;
    }

    private Arrival played(
            AsyncPlayerPreLoginEvent event, AuthState state, List<Notice> notices, Optional<String> visit) {
        boolean networked = visit.isPresent();
        PlayerName name;
        UUID id;
        if (state instanceof AuthState.Registered registered) {
            name = registered.account().name();
            id = registered.account().id();
        } else if (state instanceof AuthState.Authenticated resumed) {
            name = resumed.account().name();
            id = resumed.account().id();
        } else if (state instanceof AuthState.SecondFactor waiting) {
            name = waiting.account().name();
            id = waiting.account().id();
        } else {
            name = ((AuthState.Unregistered) state).name();
            boolean derived =
                    networked || (scheme != UuidScheme.RANDOM && name.value().equals(event.getName()));
            UUID wanted = derived ? event.getUniqueId() : scheme.idFor(name, Optional.empty(), Optional.empty());
            id = networked ? wanted : names.newcomerId(wanted);
        }
        PlayerProfile profile = null;
        if (!id.equals(event.getUniqueId()) || !name.value().equals(event.getName())) {
            profile = profiles.apply(id, name.value());
            profile.setProperties(event.getPlayerProfile().getProperties());
        }
        return new Arrival.Opens(id, state, profile, notices, visit);
    }

    private static InetSocketAddress clientAddress(AsyncPlayerPreLoginEvent event) {
        PlayerConnection connection = event.getConnection();
        InetSocketAddress address = connection == null ? null : connection.getClientAddress();
        return address == null ? new InetSocketAddress(event.getAddress(), 0) : address;
    }
}
