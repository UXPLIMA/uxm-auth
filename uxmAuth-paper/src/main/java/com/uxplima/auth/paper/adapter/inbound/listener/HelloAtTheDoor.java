package com.uxplima.auth.paper.adapter.inbound.listener;

import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import com.uxplima.auth.application.port.AccountRepository;
import com.uxplima.auth.application.premium.AtTheDoor;
import com.uxplima.auth.application.premium.LetPremiumIn;
import com.uxplima.auth.application.premium.Moves;
import com.uxplima.auth.application.premium.PremiumAdmission;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.Decision;
import com.uxplima.auth.domain.premium.Refusal;
import com.uxplima.auth.domain.state.AuthState;
import com.uxplima.auth.handshake.HelloOutcome;
import org.jspecify.annotations.Nullable;

public final class HelloAtTheDoor {

    public sealed interface Reading {

        record Usual(boolean unverified, boolean explain, boolean marked) implements Reading {

            public Usual(boolean unverified, boolean explain) {
                this(unverified, explain, false);
            }
        }

        record Premium(AuthState.Authenticated state) implements Reading {
            public Premium {
                Objects.requireNonNull(state, "state");
            }
        }

        record Refused(Refusal why, Optional<PlayerName> movedTo) implements Reading {
            public Refused {
                Objects.requireNonNull(why, "why");
                Objects.requireNonNull(movedTo, "movedTo");
            }
        }
    }

    private final Hellos hellos;
    private final @Nullable AtTheDoor door;
    private final @Nullable LetPremiumIn premium;
    private final @Nullable Moves moves;

    public HelloAtTheDoor() {
        this.hellos = Hellos.NONE;
        this.door = null;
        this.premium = null;
        this.moves = null;
    }

    public HelloAtTheDoor(Hellos hellos, AtTheDoor door, LetPremiumIn premium, Moves moves) {
        this.hellos = Objects.requireNonNull(hellos, "hellos");
        this.door = Objects.requireNonNull(door, "door");
        this.premium = Objects.requireNonNull(premium, "premium");
        this.moves = Objects.requireNonNull(moves, "moves");
    }

    public Reading read(String name, UUID profileId, InetSocketAddress address) {
        AtTheDoor mine = door;
        LetPremiumIn letIn = premium;
        if (!hellos.installed() || mine == null || letIn == null) {
            return new Reading.Usual(false, false);
        }
        Optional<HelloOutcome> outcome = hellos.take(address);
        String ip = address.getAddress().getHostAddress();
        return switch (outcome.orElse(null)) {
            case null -> new Reading.Refused(Refusal.LOOKUP_FAILED, Optional.empty());
            case HelloOutcome.NotProved notProved -> new Reading.Refused(Refusal.LOOKUP_FAILED, Optional.empty());
            case HelloOutcome.Proved proved -> admitted(mine, letIn, name, profileId, ip);
            case HelloOutcome.Decided decided -> decided(decided.decision(), name);
        };
    }

    private Reading admitted(AtTheDoor mine, LetPremiumIn letIn, String raw, UUID profileId, String ip) {
        PlayerName name = new PlayerName(raw);
        mine.passed(ip, name);
        return switch (letIn.admit(profileId, name, ip, mine.ownerAsked(ip, name))) {
            case PremiumAdmission.In in -> new Reading.Premium(in.state());
            case PremiumAdmission.Refused refused -> new Reading.Refused(refused.why(), Optional.empty());
        };
    }

    private Reading decided(Decision decision, String raw) {
        return switch (decision) {
            case Decision.Cracked cracked ->
                new Reading.Usual(cracked.unverified(), cracked.explain(), cracked.marked());
            case Decision.Refuse refuse ->
                new Reading.Refused(
                        refuse.why(),
                        refuse.why() == Refusal.PAID_NAME
                                ? Objects.requireNonNull(moves).movedTo(new PlayerName(raw))
                                : Optional.empty());
            case Decision.Handshake handshake -> new Reading.Refused(Refusal.LOOKUP_FAILED, Optional.empty());
        };
    }

    public boolean bedrockConnection(InetSocketAddress address) {
        return !hellos.installed() || hellos.takeBedrock(address);
    }

    public Optional<AccountRepository.Renamed> untoldMove(UUID accountId) {
        Moves mine = moves;
        return mine == null ? Optional.empty() : mine.untold(accountId);
    }

    public void toldMove(UUID accountId) {
        Moves mine = moves;
        if (mine != null) {
            mine.told(accountId);
        }
    }
}
