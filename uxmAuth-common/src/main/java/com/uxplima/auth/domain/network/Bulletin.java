package com.uxplima.auth.domain.network;

import java.time.Duration;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

import com.uxplima.auth.domain.name.PlayerName;

public sealed interface Bulletin {

    record SessionsEnded(UUID account, Optional<String> keep) implements Bulletin {
        public SessionsEnded {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(keep, "keep");
            keep.ifPresent(visit -> {
                if (!VISIT.matcher(visit).matches()) {
                    throw new IllegalArgumentException("A visit is letters, digits and dashes, up to 64: " + visit);
                }
            });
        }
    }

    record LetIn(UUID account, String nonce) implements Bulletin {
        public LetIn {
            Objects.requireNonNull(account, "account");
            if (!VISIT.matcher(Objects.requireNonNull(nonce, "nonce")).matches()) {
                throw new IllegalArgumentException("A nonce is letters, digits and dashes, up to 64: " + nonce);
            }
        }
    }

    enum By {
        STAFF,
        OWNER
    }

    record Unregistered(UUID account, By by) implements Bulletin {
        public Unregistered {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(by, "by");
        }

        public Unregistered(UUID account) {
            this(account, By.STAFF);
        }
    }

    record Rejoin(UUID account, By by) implements Bulletin {
        public Rejoin {
            Objects.requireNonNull(account, "account");
            Objects.requireNonNull(by, "by");
        }

        public Rejoin(UUID account) {
            this(account, By.STAFF);
        }
    }

    sealed interface Alert extends Bulletin {}

    record FailedLogin(String address) implements Alert {
        public FailedLogin {
            requireText(address, "address");
        }
    }

    record Banned(String address, Duration length) implements Alert {
        public Banned {
            requireText(address, "address");
            if (Objects.requireNonNull(length, "length").isNegative() || length.isZero()) {
                throw new IllegalArgumentException("A ban lasts a while: " + length);
            }
        }
    }

    record SharedAddress(PlayerName name, String address, int accounts) implements Alert {
        public SharedAddress {
            Objects.requireNonNull(name, "name");
            requireText(address, "address");
            if (accounts < 2) {
                throw new IllegalArgumentException("An address is shared by two accounts or more: " + accounts);
            }
        }
    }

    record StaffActed(Optional<PlayerName> actor, String action, String target) implements Alert {
        public StaffActed {
            Objects.requireNonNull(actor, "actor");
            if (!ACTION.matcher(Objects.requireNonNull(action, "action")).matches()) {
                throw new IllegalArgumentException("A staff action is its key: " + action);
            }
            requireText(target, "target");
        }
    }

    private static void requireText(String text, String what) {
        if (Objects.requireNonNull(text, what).isBlank()) {
            throw new IllegalArgumentException("An alert names its " + what);
        }
    }

    Pattern VISIT = Pattern.compile("[A-Za-z0-9-]{1,64}");

    Pattern ACTION = Pattern.compile("[a-z0-9-]{1,32}");
}
