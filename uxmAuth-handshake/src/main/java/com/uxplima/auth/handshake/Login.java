package com.uxplima.auth.handshake;

import java.net.InetSocketAddress;

import net.minecraft.network.protocol.login.ServerboundHelloPacket;

interface Login {

    InetSocketAddress address();

    String host();

    boolean askForKey(ServerboundHelloPacket hello);

    boolean proved();

    boolean bedrock();
}
