package com.uxplima.auth.application.lane;

public final class LaneFullException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public LaneFullException() {
        super("the hashing lane is full or closed");
    }
}
