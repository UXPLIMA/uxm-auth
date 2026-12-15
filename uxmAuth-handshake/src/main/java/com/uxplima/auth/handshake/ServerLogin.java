package com.uxplima.auth.handshake;

import java.lang.reflect.Field;
import java.net.InetSocketAddress;
import java.util.Objects;
import java.util.Optional;

import io.netty.channel.Channel;
import io.netty.util.AttributeKey;
import net.minecraft.network.Connection;
import net.minecraft.network.HandlerNames;
import net.minecraft.network.protocol.login.ClientboundHelloPacket;
import net.minecraft.network.protocol.login.ServerboundHelloPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.jspecify.annotations.Nullable;

final class ServerLogin implements Login {

    private static final String FLOODGATE_PLAYER = "floodgate-player";

    static final @Nullable Field CHALLENGE = challengeField();

    private final Channel channel;
    private final Connection connection;
    private final ServerLoginPacketListenerImpl listener;
    private final InetSocketAddress address;

    private ServerLogin(
            Channel channel, Connection connection, ServerLoginPacketListenerImpl listener, InetSocketAddress address) {
        this.channel = channel;
        this.connection = connection;
        this.listener = listener;
        this.address = address;
    }

    static Optional<Login> of(Channel channel) {
        if (!(channel.pipeline().get(HandlerNames.PACKET_HANDLER) instanceof Connection connection)
                || !(connection.getPacketListener() instanceof ServerLoginPacketListenerImpl listener)
                || !(connection.getRemoteAddress() instanceof InetSocketAddress address)
                || CHALLENGE == null) {
            return Optional.empty();
        }
        return Optional.of(new ServerLogin(channel, connection, listener, address));
    }

    @Override
    public InetSocketAddress address() {
        return address;
    }

    @Override
    public String host() {
        return Objects.requireNonNullElse(connection.hostname, "");
    }

    @Override
    public boolean askForKey(ServerboundHelloPacket hello) {
        if (listener.state != ServerLoginPacketListenerImpl.State.HELLO) {
            return false;
        }
        listener.requestedUsername = hello.name();
        listener.requestedUuid = hello.profileId();
        listener.state = ServerLoginPacketListenerImpl.State.KEY;
        byte[] key = MinecraftServer.getServer().getKeyPair().getPublic().getEncoded();
        connection.send(new ClientboundHelloPacket("", key, challenge(), true));
        return true;
    }

    @Override
    public boolean proved() {
        return listener.state == ServerLoginPacketListenerImpl.State.AUTHENTICATING;
    }

    @Override
    public boolean bedrock() {
        return AttributeKey.exists(FLOODGATE_PLAYER)
                && channel.attr(AttributeKey.valueOf(FLOODGATE_PLAYER)).get() != null;
    }

    private byte[] challenge() {
        try {
            return (byte[])
                    Objects.requireNonNull(Objects.requireNonNull(CHALLENGE).get(listener), "challenge");
        } catch (IllegalAccessException refused) {
            throw new IllegalStateException("The login's challenge cannot be read", refused);
        }
    }

    private static @Nullable Field challengeField() {
        try {
            Field field = ServerLoginPacketListenerImpl.class.getDeclaredField("challenge");
            if (field.getType() != byte[].class) {
                return null;
            }
            field.setAccessible(true);
            return field;
        } catch (NoSuchFieldException | RuntimeException missing) {
            return null;
        }
    }
}
