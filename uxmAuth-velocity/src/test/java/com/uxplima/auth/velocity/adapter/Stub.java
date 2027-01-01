package com.uxplima.auth.velocity.adapter;

import java.lang.reflect.Proxy;
import java.util.function.BiFunction;

import org.jspecify.annotations.Nullable;

public final class Stub {

    private Stub() {}

    public static <T> T of(Class<T> type, BiFunction<String, Object[], @Nullable Object> answers) {
        return type.cast(Proxy.newProxyInstance(
                type.getClassLoader(), new Class<?>[] {type}, (proxy, method, args) -> switch (method.getName()) {
                    case "equals" -> proxy == args[0];
                    case "hashCode" -> System.identityHashCode(proxy);
                    case "toString" -> type.getSimpleName();
                    default -> answers.apply(method.getName(), args == null ? new Object[0] : args);
                }));
    }
}
