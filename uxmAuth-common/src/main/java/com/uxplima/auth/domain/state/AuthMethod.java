package com.uxplima.auth.domain.state;

public enum AuthMethod {
    PASSWORD,
    REGISTERED,
    PREMIUM,
    BEDROCK,
    SESSION,
    FORCED,
    NETWORK,
    NETWORK_SESSION;

    public boolean fromTheNetwork() {
        return this == NETWORK || this == NETWORK_SESSION;
    }

    public boolean remembered() {
        return this == SESSION || this == NETWORK_SESSION;
    }
}
