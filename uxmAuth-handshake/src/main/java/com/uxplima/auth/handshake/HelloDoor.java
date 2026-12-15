package com.uxplima.auth.handshake;

import java.net.InetSocketAddress;
import java.util.concurrent.CompletableFuture;

import com.uxplima.auth.domain.premium.Decision;

public interface HelloDoor {

    CompletableFuture<Decision> decide(String name, InetSocketAddress address, String host);

    void failed(InetSocketAddress address, String name);
}
