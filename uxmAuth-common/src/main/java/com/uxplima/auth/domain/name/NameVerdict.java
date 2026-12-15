package com.uxplima.auth.domain.name;

import java.util.Objects;

public sealed interface NameVerdict {

    record Accepted(PlayerName name) implements NameVerdict {
        public Accepted {
            Objects.requireNonNull(name, "name");
        }
    }

    record TooShort(int minimum) implements NameVerdict {}

    record TooLong(int maximum) implements NameVerdict {}

    record BadCharacters() implements NameVerdict {}

    record Blocked(String word) implements NameVerdict {
        public Blocked {
            Objects.requireNonNull(word, "word");
        }
    }

    record WrongCase(PlayerName registered) implements NameVerdict {
        public WrongCase {
            Objects.requireNonNull(registered, "registered");
        }
    }
}
