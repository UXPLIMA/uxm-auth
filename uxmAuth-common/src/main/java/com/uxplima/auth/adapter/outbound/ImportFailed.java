package com.uxplima.auth.adapter.outbound;

public final class ImportFailed extends IllegalStateException {

    private static final long serialVersionUID = 1L;

    public ImportFailed(String message, Throwable cause) {
        super(message, cause);
    }
}
