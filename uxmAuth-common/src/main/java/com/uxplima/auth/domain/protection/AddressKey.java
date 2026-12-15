package com.uxplima.auth.domain.protection;

import java.net.Inet6Address;
import java.net.InetAddress;
import java.util.Objects;
import java.util.Optional;
import java.util.StringJoiner;

import org.jspecify.annotations.Nullable;

public final class AddressKey {

    private static final int PREFIX_HEXTETS = 4;
    private static final int WIDE_HEXTETS = 3;

    private AddressKey() {}

    public static boolean isAddress(String text) {
        Objects.requireNonNull(text, "text");
        try {
            InetAddress.ofLiteral(text);
            return true;
        } catch (IllegalArgumentException notALiteral) {
            return false;
        }
    }

    public static String of(String address) {
        Objects.requireNonNull(address, "address");
        if (address.indexOf(':') < 0) {
            return address;
        }
        InetAddress parsed = literal(address);
        if (parsed == null) {
            return address;
        }
        if (!(parsed instanceof Inet6Address)) {
            return parsed.getHostAddress();
        }
        return prefix(parsed.getAddress(), PREFIX_HEXTETS);
    }

    public static Optional<String> wide(String address) {
        Objects.requireNonNull(address, "address");
        if (address.indexOf(':') < 0) {
            return Optional.empty();
        }
        InetAddress parsed = literal(address);
        if (!(parsed instanceof Inet6Address)) {
            return Optional.empty();
        }
        return Optional.of(prefix(parsed.getAddress(), WIDE_HEXTETS));
    }

    private static @Nullable InetAddress literal(String address) {
        try {
            return InetAddress.ofLiteral(address);
        } catch (IllegalArgumentException notALiteral) {
            return null;
        }
    }

    private static String prefix(byte[] bytes, int hextets) {
        StringJoiner prefix = new StringJoiner(":", "", "::/" + (hextets * 16));
        for (int hextet = 0; hextet < hextets; hextet++) {
            int value = ((bytes[2 * hextet] & 0xff) << 8) | (bytes[2 * hextet + 1] & 0xff);
            prefix.add(Integer.toHexString(value));
        }
        return prefix.toString();
    }
}
