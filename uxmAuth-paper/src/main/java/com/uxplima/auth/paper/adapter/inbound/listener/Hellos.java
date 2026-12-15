package com.uxplima.auth.paper.adapter.inbound.listener;

import java.net.InetSocketAddress;
import java.util.Optional;

import com.uxplima.auth.handshake.HelloOutcome;

public interface Hellos {

    Hellos NONE = new Hellos() {
        @Override
        public boolean installed() {
            return false;
        }

        @Override
        public Optional<HelloOutcome> take(InetSocketAddress address) {
            return Optional.empty();
        }

        @Override
        public boolean takeBedrock(InetSocketAddress address) {
            return false;
        }
    };

    boolean installed();

    Optional<HelloOutcome> take(InetSocketAddress address);

    boolean takeBedrock(InetSocketAddress address);
}
