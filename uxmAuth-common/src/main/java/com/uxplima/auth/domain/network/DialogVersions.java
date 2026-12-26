package com.uxplima.auth.domain.network;

public final class DialogVersions {

    static final int FIRST = 771;

    private DialogVersions() {}

    public static boolean read(int protocol) {
        return protocol < 0 || protocol >= FIRST;
    }
}
