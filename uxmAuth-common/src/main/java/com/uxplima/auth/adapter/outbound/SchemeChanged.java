package com.uxplima.auth.adapter.outbound;

public final class SchemeChanged extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public SchemeChanged(String message) {
        super(message);
    }
}
