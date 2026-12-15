package com.uxplima.auth.velocity.adapter.outbound.limbo;

import java.lang.reflect.InvocationTargetException;
import java.util.Objects;
import java.util.Optional;

public final class LimboKits {

    static final String TWO_MARK = "net.elytrium.limboapi.api.world.chunk.Dimension";

    static final String ONE_MARK = "net.elytrium.limboapi.api.chunk.Dimension";

    static final String TWO = "com.uxplima.auth.velocity.adapter.outbound.limbo.two.LimboTwo";
    static final String ONE = "com.uxplima.auth.velocity.adapter.outbound.limbo.one.LimboOne";

    private LimboKits() {}

    public static Optional<LimboKit> of(Object factory) {
        ClassLoader limbo =
                Objects.requireNonNull(factory, "factory").getClass().getClassLoader();
        if (limbo == null) {
            return Optional.empty();
        }
        if (present(limbo, TWO_MARK)) {
            return Optional.of(load(TWO));
        }
        if (present(limbo, ONE_MARK)) {
            return Optional.of(load(ONE));
        }
        return Optional.empty();
    }

    private static boolean present(ClassLoader loader, String name) {
        try {
            Class.forName(name, false, loader);
            return true;
        } catch (ClassNotFoundException absent) {
            return false;
        }
    }

    private static LimboKit load(String kit) {
        try {
            return Class.forName(kit, true, LimboKits.class.getClassLoader())
                    .asSubclass(LimboKit.class)
                    .getDeclaredConstructor()
                    .newInstance();
        } catch (ClassNotFoundException
                | NoSuchMethodException
                | InstantiationException
                | IllegalAccessException
                | InvocationTargetException missing) {
            throw new IllegalStateException("The jar is missing " + kit + ".", missing);
        }
    }
}
