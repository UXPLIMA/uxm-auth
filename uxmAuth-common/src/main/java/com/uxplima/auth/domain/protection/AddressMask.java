package com.uxplima.auth.domain.protection;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.util.Objects;

public final class AddressMask {

    private static final String HIDDEN = "x";

    private AddressMask() {}

    public static String of(String address) {
        Objects.requireNonNull(address, "address");
        if (!AddressKey.isAddress(address)) {
            return HIDDEN;
        }
        InetAddress parsed = InetAddress.ofLiteral(address);
        byte[] bytes = parsed.getAddress();
        if (parsed instanceof Inet4Address) {
            return (bytes[0] & 0xff) + "." + (bytes[1] & 0xff) + ".x.x";
        }
        int first = ((bytes[0] & 0xff) << 8) | (bytes[1] & 0xff);
        int second = ((bytes[2] & 0xff) << 8) | (bytes[3] & 0xff);
        return Integer.toHexString(first) + ":" + Integer.toHexString(second) + ":x";
    }
}
