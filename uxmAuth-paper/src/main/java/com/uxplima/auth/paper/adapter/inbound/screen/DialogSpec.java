package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.List;
import java.util.Objects;

import net.kyori.adventure.text.Component;

public record DialogSpec(
        Component title,
        List<Component> body,
        List<Input> inputs,
        List<Button> buttons,
        boolean canClose,
        int columns) {

    public static final int TWO_COLUMNS = 2;

    public DialogSpec {
        Objects.requireNonNull(title, "title");
        body = List.copyOf(Objects.requireNonNull(body, "body"));
        inputs = List.copyOf(Objects.requireNonNull(inputs, "inputs"));
        buttons = List.copyOf(Objects.requireNonNull(buttons, "buttons"));
        if (columns < 1) {
            throw new IllegalArgumentException("A screen has at least one column of buttons");
        }
    }

    public DialogSpec(
            Component title, List<Component> body, List<Input> inputs, List<Button> buttons, boolean canClose) {
        this(title, body, inputs, buttons, canClose, TWO_COLUMNS);
    }

    public sealed interface Input {
        String key();

        Component label();
    }

    public record TextInput(String key, Component label, int maxLength) implements Input {
        public TextInput {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    public record Toggle(String key, Component label) implements Input {
        public Toggle {
            Objects.requireNonNull(key, "key");
            Objects.requireNonNull(label, "label");
        }
    }

    public record Button(Component label, String action) {
        public Button {
            Objects.requireNonNull(label, "label");
            Objects.requireNonNull(action, "action");
        }
    }
}
