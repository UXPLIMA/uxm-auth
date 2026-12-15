package com.uxplima.auth.adapter.outbound;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public record ScreenSettings(
        WaitingRoom waitingRoom,
        Cancel cancel,
        boolean canClose,
        boolean pinPad,
        Rules rules,
        Screen register,
        Screen login,
        Screen pin,
        String loginWorld,
        Screen replace,
        Screen captcha,
        Screen code,
        Screen recover,
        boolean chatInput) {

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin,
            String loginWorld,
            Screen replace,
            Screen captcha,
            Screen code,
            Screen recover) {
        this(
                waitingRoom,
                cancel,
                canClose,
                pinPad,
                rules,
                register,
                login,
                pin,
                loginWorld,
                replace,
                captcha,
                code,
                recover,
                false);
    }

    public static final String LOGIN_WORLD = "uxmauth_login";

    static final Map<String, List<String>> LABELS = Map.of(
            "register", List.of("password", "confirm", "accept", "remember", "submit", "cancel"),
            "login", List.of("password", "remember", "submit", "claim", "forgot", "cancel"),
            "pin", List.of("erase", "enter", "cancel", "remember", "entered", "repeat", "mask"),
            "replace", List.of("password", "confirm", "submit", "cancel"),
            "captcha", List.of("code", "submit", "cancel"),
            "code", List.of("code", "submit", "cancel"),
            "recover", List.of("code", "password", "submit", "cancel"));

    public ScreenSettings {
        Objects.requireNonNull(loginWorld, "loginWorld");
        if (loginWorld.isBlank()) {
            throw new IllegalArgumentException("login-world-name names no world");
        }
        Objects.requireNonNull(waitingRoom, "waitingRoom");
        Objects.requireNonNull(cancel, "cancel");
        Objects.requireNonNull(rules, "rules");
        Objects.requireNonNull(register, "register");
        Objects.requireNonNull(login, "login");
        Objects.requireNonNull(pin, "pin");
        Objects.requireNonNull(replace, "replace");
        Objects.requireNonNull(captcha, "captcha");
        Objects.requireNonNull(code, "code");
        Objects.requireNonNull(recover, "recover");
    }

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin,
            String loginWorld,
            Screen replace,
            Screen captcha,
            Screen code) {
        this(
                waitingRoom,
                cancel,
                canClose,
                pinPad,
                rules,
                register,
                login,
                pin,
                loginWorld,
                replace,
                captcha,
                code,
                shipped("recover"));
    }

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin,
            String loginWorld,
            Screen replace,
            Screen captcha) {
        this(
                waitingRoom,
                cancel,
                canClose,
                pinPad,
                rules,
                register,
                login,
                pin,
                loginWorld,
                replace,
                captcha,
                shipped("code"));
    }

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin,
            String loginWorld,
            Screen replace) {
        this(
                waitingRoom,
                cancel,
                canClose,
                pinPad,
                rules,
                register,
                login,
                pin,
                loginWorld,
                replace,
                shipped("captcha"));
    }

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin,
            String loginWorld) {
        this(waitingRoom, cancel, canClose, pinPad, rules, register, login, pin, loginWorld, shippedReplace());
    }

    public static Screen shippedReplace() {
        return shipped("replace");
    }

    private static Screen shipped(String name) {
        Map<String, String> labels = new java.util.LinkedHashMap<>();
        for (String label : LABELS.getOrDefault(name, List.of())) {
            labels.put(label, "@screen." + name + "." + label);
        }
        return new Screen("@screen." + name + ".title", List.of("@screen." + name + ".body"), labels);
    }

    public ScreenSettings(
            WaitingRoom waitingRoom,
            Cancel cancel,
            boolean canClose,
            boolean pinPad,
            Rules rules,
            Screen register,
            Screen login,
            Screen pin) {
        this(waitingRoom, cancel, canClose, pinPad, rules, register, login, pin, LOGIN_WORLD);
    }

    public enum WaitingRoom {
        DIALOG,
        FROZEN,
        LOGIN_WORLD
    }

    public enum Cancel {
        KICK,
        WORLD
    }

    public record Rules(boolean enabled, List<String> lines) {
        public Rules {
            lines = List.copyOf(Objects.requireNonNull(lines, "lines"));
        }
    }

    public record Screen(String title, List<String> body, Map<String, String> labels) {
        public Screen {
            Objects.requireNonNull(title, "title");
            body = List.copyOf(Objects.requireNonNull(body, "body"));
            labels = Map.copyOf(Objects.requireNonNull(labels, "labels"));
        }

        public String label(String name) {
            return labels.getOrDefault(Objects.requireNonNull(name, "name"), "");
        }
    }
}
