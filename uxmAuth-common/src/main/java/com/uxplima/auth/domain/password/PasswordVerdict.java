package com.uxplima.auth.domain.password;

import java.util.Objects;
import java.util.Set;

public sealed interface PasswordVerdict {

    record Accepted() implements PasswordVerdict {}

    record TooShort(int minimum) implements PasswordVerdict {}

    record TooLong(int maximum) implements PasswordVerdict {}

    record TooLongForTheHash(int maximumBytes) implements PasswordVerdict {}

    record BadCharacters() implements PasswordVerdict {}

    record Common() implements PasswordVerdict {}

    record Breached() implements PasswordVerdict {}

    record Missing(Set<CharClass> classes) implements PasswordVerdict {
        public Missing {
            classes = Set.copyOf(Objects.requireNonNull(classes, "classes"));
        }
    }
}
