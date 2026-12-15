package com.uxplima.auth.adapter.outbound.mail;

import java.io.IOException;

public final class SmtpRefused extends IOException {

    private static final long serialVersionUID = 1L;

    private final int code;
    private final String step;

    SmtpRefused(String step, int code) {
        super("the mail server answered " + code + " at " + step);
        this.step = step;
        this.code = code;
    }

    SmtpRefused(String step, String why) {
        super("the mail server cannot be used at " + step + ": " + why);
        this.step = step;
        this.code = 0;
    }

    public int code() {
        return code;
    }

    public String step() {
        return step;
    }
}
