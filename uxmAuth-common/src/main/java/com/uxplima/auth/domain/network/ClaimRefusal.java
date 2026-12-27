package com.uxplima.auth.domain.network;

public enum ClaimRefusal {
    MALFORMED("Check that the proxy and every server run the same uxmAuth."),
    BAD_SIGNATURE(
            "Check that network.secret is the same on the proxy and on every server. Empty, a server makes it from"
                    + " Velocity's forwarding secret, but a proxy that has a network-secret.txt uses that file: copy it here."),
    OUTDATED("The other side runs an older uxmAuth. Update uxmAuth on the proxy and on every server together."),
    STALE("Check that the clocks of the proxy and the servers agree."),
    NOT_THIS_PLAYER("It names another player than the one it came with."),
    WRONG_SERVER("Check that network.server-name on this server is its name in velocity.toml, or leave it empty."),
    REPLAYED("A copy of a claim that was taken already came again; someone may be replaying claims.");

    private final String advice;

    ClaimRefusal(String advice) {
        this.advice = advice;
    }

    public String advice() {
        return advice;
    }
}
