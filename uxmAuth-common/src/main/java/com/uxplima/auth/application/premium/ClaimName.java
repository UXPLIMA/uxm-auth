package com.uxplima.auth.application.premium;

import java.util.Objects;
import java.util.UUID;
import java.util.function.Supplier;

import com.uxplima.auth.application.Sessions;
import com.uxplima.auth.domain.account.AccountKind;
import com.uxplima.auth.domain.name.PlayerName;
import com.uxplima.auth.domain.premium.NameRule;
import com.uxplima.auth.domain.state.AuthState;

public final class ClaimName {

    public enum Result {
        ASKED,
        ALREADY_PREMIUM,
        NOT_THIS_RULE,
        SHARED_ADDRESS,
        GONE
    }

    private final Sessions sessions;
    private final AtTheDoor door;
    private final Supplier<NameRule> rule;

    public ClaimName(Sessions sessions, AtTheDoor door, Supplier<NameRule> rule) {
        this.sessions = Objects.requireNonNull(sessions, "sessions");
        this.door = Objects.requireNonNull(door, "door");
        this.rule = Objects.requireNonNull(rule, "rule");
    }

    public Result claim(UUID connection, String address) {
        Objects.requireNonNull(connection, "connection");
        Objects.requireNonNull(address, "address");
        if (!takesClaims()) {
            return Result.NOT_THIS_RULE;
        }
        AuthState state = sessions.state(connection).orElse(null);
        return switch (state) {
            case null -> Result.GONE;
            case AuthState.Authenticated in when in.account().kind() != AccountKind.CRACKED -> Result.ALREADY_PREMIUM;
            case AuthState.Authenticated in -> owner(address, in.account().name());
            case AuthState.Replacing replacing ->
                owner(address, replacing.account().name());
            case AuthState.SettingUp held -> owner(address, held.account().name());
            case AuthState.Registered registered ->
                asked(address, registered.account().name());
            case AuthState.SecondFactor waiting ->
                asked(address, waiting.account().name());
            case AuthState.Unregistered unregistered -> asked(address, unregistered.name());
        };
    }

    public boolean takesClaims() {
        NameRule now = rule.get();
        return now == NameRule.AUTOMATIC || now == NameRule.OPT_IN;
    }

    private Result owner(String address, PlayerName name) {
        return door.ownerAsks(address, name) ? Result.ASKED : Result.SHARED_ADDRESS;
    }

    private Result asked(String address, PlayerName name) {
        return door.claim(address, name) ? Result.ASKED : Result.SHARED_ADDRESS;
    }
}
