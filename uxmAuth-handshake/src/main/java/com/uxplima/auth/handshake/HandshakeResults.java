package com.uxplima.auth.handshake;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import com.uxplima.auth.domain.premium.Decision;

public final class HandshakeResults {

    private sealed interface Entry {}

    private record Asked(Login login, String name) implements Entry {}

    private record Let(Decision decision) implements Entry {}

    private record Bedrock() implements Entry {}

    private final Map<InetSocketAddress, Entry> entries = new ConcurrentHashMap<>();

    public Optional<HelloOutcome> take(InetSocketAddress address) {
        Entry entry = entries.remove(Objects.requireNonNull(address, "address"));
        return switch (entry) {
            case null -> Optional.empty();
            case Asked asked ->
                Optional.of(asked.login().proved() ? new HelloOutcome.Proved() : new HelloOutcome.NotProved());
            case Let let -> Optional.of(new HelloOutcome.Decided(let.decision()));
            case Bedrock bedrock -> Optional.empty();
        };
    }

    public boolean takeBedrock(InetSocketAddress address) {
        Objects.requireNonNull(address, "address");
        Entry entry = entries.get(address);
        return entry instanceof Bedrock && entries.remove(address, entry);
    }

    void asked(Login login, String name) {
        entries.put(login.address(), new Asked(login, name));
    }

    void let(InetSocketAddress address, Decision decision) {
        entries.put(address, new Let(decision));
    }

    void bedrock(InetSocketAddress address) {
        entries.put(address, new Bedrock());
    }

    Optional<String> closed(InetSocketAddress address) {
        Entry entry = entries.remove(address);
        return entry instanceof Asked asked ? Optional.of(asked.name()) : Optional.empty();
    }

    int size() {
        return entries.size();
    }
}
