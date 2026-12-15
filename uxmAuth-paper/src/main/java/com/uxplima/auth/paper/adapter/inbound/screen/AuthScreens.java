package com.uxplima.auth.paper.adapter.inbound.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.uxplima.auth.adapter.outbound.PasswordWords;
import com.uxplima.auth.adapter.outbound.ScreenSettings;
import com.uxplima.auth.application.message.Keys;
import com.uxplima.auth.domain.password.PasswordVerdict;
import com.uxplima.uxmlib.text.Text;
import com.uxplima.uxmlib.text.message.MessageKey;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;
import org.jspecify.annotations.Nullable;

public final class AuthScreens {

    public static final String REGISTER = "register";

    public static final String LOGIN = "login";
    public static final String CANCEL = "cancel";

    public static final String REPLACE = "replace";

    public static final String CAPTCHA = "captcha";

    public static final String FACTOR = "factor";

    public static final int LONGEST_CODE = 16;

    public static final String CODE = "code";

    public static final String CLAIM = "claim";

    public static final String FORGOT = "forgot";

    public static final String RECOVER = "recover";
    public static final String BACK = "back";

    public static final String PASSWORD = "password";

    public static final String CONFIRM = "confirm";
    public static final String ACCEPT = "accept";

    public static final String REMEMBER = "remember";

    static final int PAD_COLUMNS = 3;

    private static final String KEY_MARK = "@";

    private final Supplier<ScreenSettings> screens;
    private final Supplier<AuthSettings.Passwords> passwords;
    private final Messages messages;
    private final Styler styler;
    private final BooleanSupplier claimable;
    private final BooleanSupplier remembering;
    private final BooleanSupplier recoverable;

    public AuthScreens(
            Supplier<ScreenSettings> screens,
            Supplier<AuthSettings.Passwords> passwords,
            Messages messages,
            Styler styler) {
        this(screens, passwords, messages, styler, () -> false);
    }

    public AuthScreens(
            Supplier<ScreenSettings> screens,
            Supplier<AuthSettings.Passwords> passwords,
            Messages messages,
            Styler styler,
            BooleanSupplier claimable) {
        this(screens, passwords, messages, styler, claimable, () -> false);
    }

    public AuthScreens(
            Supplier<ScreenSettings> screens,
            Supplier<AuthSettings.Passwords> passwords,
            Messages messages,
            Styler styler,
            BooleanSupplier claimable,
            BooleanSupplier remembering) {
        this(screens, passwords, messages, styler, claimable, remembering, () -> false);
    }

    public AuthScreens(
            Supplier<ScreenSettings> screens,
            Supplier<AuthSettings.Passwords> passwords,
            Messages messages,
            Styler styler,
            BooleanSupplier claimable,
            BooleanSupplier remembering,
            BooleanSupplier recoverable) {
        this.screens = Objects.requireNonNull(screens, "screens");
        this.passwords = Objects.requireNonNull(passwords, "passwords");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.styler = Objects.requireNonNull(styler, "styler");
        this.claimable = Objects.requireNonNull(claimable, "claimable");
        this.remembering = Objects.requireNonNull(remembering, "remembering");
        this.recoverable = Objects.requireNonNull(recoverable, "recoverable");
    }

    public DialogSpec register(Audience reader, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        if (settings.pinPad()) {
            return pad(reader, reason, 0, false, true);
        }
        ScreenSettings.Screen screen = settings.register();
        List<Component> body = start(reason);
        if (settings.rules().enabled()) {
            settings.rules().lines().forEach(line -> body.add(text(reader, line)));
        }
        screen.body().forEach(line -> body.add(text(reader, line)));
        List<DialogSpec.Input> inputs = new ArrayList<>();
        inputs.add(password(reader, screen, PASSWORD));
        if (passwords.get().confirmOnRegister()) {
            inputs.add(password(reader, screen, CONFIRM));
        }
        if (settings.rules().enabled()) {
            inputs.add(new DialogSpec.Toggle(ACCEPT, text(reader, screen.label(ACCEPT))));
        }
        remember(reader, screen).ifPresent(inputs::add);
        return new DialogSpec(
                text(reader, screen.title()), body, inputs, buttons(reader, screen, REGISTER), settings.canClose());
    }

    public DialogSpec replace(Audience reader, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        ScreenSettings.Screen screen = settings.replace();
        List<Component> body = start(reason);
        screen.body().forEach(line -> body.add(text(reader, line)));
        return new DialogSpec(
                text(reader, screen.title()),
                body,
                List.of(password(reader, screen, PASSWORD), password(reader, screen, CONFIRM)),
                buttons(reader, screen, REPLACE),
                settings.canClose());
    }

    public DialogSpec captcha(Audience reader, String code, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        Objects.requireNonNull(code, "code");
        ScreenSettings settings = screens.get();
        ScreenSettings.Screen screen = settings.captcha();
        List<Component> body = start(reason);
        screen.body().forEach(line -> body.add(text(reader, line, Text.placeholder(CODE, code))));
        return new DialogSpec(
                text(reader, screen.title()),
                body,
                List.of(new DialogSpec.TextInput(CODE, text(reader, screen.label(CODE)), code.length())),
                buttons(reader, screen, CAPTCHA),
                settings.canClose());
    }

    public DialogSpec code(Audience reader, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        ScreenSettings.Screen screen = settings.code();
        List<Component> body = start(reason);
        screen.body().forEach(line -> body.add(text(reader, line)));
        return new DialogSpec(
                text(reader, screen.title()),
                body,
                List.of(new DialogSpec.TextInput(CODE, text(reader, screen.label(CODE)), LONGEST_CODE)),
                buttons(reader, screen, FACTOR),
                settings.canClose());
    }

    public DialogSpec recover(Audience reader, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        ScreenSettings.Screen screen = settings.recover();
        List<Component> body = start(reason);
        screen.body().forEach(line -> body.add(text(reader, line)));
        return new DialogSpec(
                text(reader, screen.title()),
                body,
                List.of(
                        new DialogSpec.TextInput(CODE, text(reader, screen.label(CODE)), LONGEST_CODE),
                        password(reader, screen, PASSWORD)),
                List.of(
                        new DialogSpec.Button(text(reader, screen.label("submit")), RECOVER),
                        new DialogSpec.Button(text(reader, screen.label(CANCEL)), BACK)),
                settings.canClose());
    }

    public DialogSpec replace(Audience reader, PasswordVerdict why) {
        Objects.requireNonNull(why, "why");
        return replace(reader, PasswordWords.reason(messages, reader, why).orElse(null));
    }

    public DialogSpec login(Audience reader, @Nullable Component reason) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        if (settings.pinPad()) {
            return pad(reader, reason, 0, false, false);
        }
        ScreenSettings.Screen screen = settings.login();
        List<Component> body = start(reason);
        screen.body().forEach(line -> body.add(text(reader, line)));
        List<DialogSpec.Input> inputs = new ArrayList<>();
        inputs.add(password(reader, screen, PASSWORD));
        remember(reader, screen).ifPresent(inputs::add);
        return new DialogSpec(
                text(reader, screen.title()), body, inputs, loginButtons(reader, screen), settings.canClose());
    }

    public DialogSpec pad(
            Audience reader, @Nullable Component reason, int entered, boolean repeating, boolean registering) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings settings = screens.get();
        ScreenSettings.Screen pin = settings.pin();
        List<Component> body = start(reason);
        if (registering && settings.rules().enabled()) {
            settings.rules().lines().forEach(line -> body.add(text(reader, line)));
        }
        pin.body().forEach(line -> body.add(text(reader, line)));
        if (repeating) {
            body.add(text(reader, pin.label("repeat")));
        }
        Component mask = text(reader, pin.label("mask"));
        Component code = Component.join(JoinConfiguration.noSeparators(), Collections.nCopies(entered, mask));
        body.add(text(reader, pin.label("entered"), Placeholder.component("code", code)));
        List<DialogSpec.Input> inputs = new ArrayList<>();
        if (registering && settings.rules().enabled()) {
            inputs.add(new DialogSpec.Toggle(
                    ACCEPT, text(reader, settings.register().label(ACCEPT))));
        }
        remember(reader, pin).ifPresent(inputs::add);
        return new DialogSpec(
                text(reader, pin.title()), body, inputs, padButtons(reader, pin), settings.canClose(), PAD_COLUMNS);
    }

    private List<DialogSpec.Button> padButtons(Audience reader, ScreenSettings.Screen pin) {
        List<DialogSpec.Button> buttons = new ArrayList<>();
        for (int digit = 1; digit <= 9; digit++) {
            buttons.add(new DialogSpec.Button(Component.text(digit), PinPad.digit(digit)));
        }
        buttons.add(new DialogSpec.Button(text(reader, pin.label("erase")), PinPad.ERASE));
        buttons.add(new DialogSpec.Button(Component.text(0), PinPad.digit(0)));
        buttons.add(new DialogSpec.Button(text(reader, pin.label("enter")), PinPad.ENTER));
        buttons.add(new DialogSpec.Button(text(reader, pin.label(CANCEL)), CANCEL));
        return buttons;
    }

    public boolean answersInChat() {
        return screens.get().chatInput();
    }

    public List<Component> rulesInChat(Audience reader) {
        Objects.requireNonNull(reader, "reader");
        ScreenSettings.Rules rules = screens.get().rules();
        if (!rules.enabled()) {
            return List.of();
        }
        List<Component> lines = new ArrayList<>();
        rules.lines().forEach(line -> lines.add(text(reader, line)));
        lines.add(messages.render(
                reader, screens.get().chatInput() ? Keys.RULES_ACCEPTED_BY_CHAT : Keys.RULES_ACCEPTED_BY_REGISTERING));
        return lines;
    }

    private static List<Component> start(@Nullable Component reason) {
        List<Component> body = new ArrayList<>();
        if (reason != null) {
            body.add(reason);
        }
        return body;
    }

    private DialogSpec.TextInput password(Audience reader, ScreenSettings.Screen screen, String key) {
        return new DialogSpec.TextInput(
                key, text(reader, screen.label(key)), passwords.get().maxLength());
    }

    public boolean offersClaim() {
        ScreenSettings settings = screens.get();
        return claimable.getAsBoolean()
                && !settings.pinPad()
                && !settings.login().label(CLAIM).isEmpty();
    }

    public boolean offersRecovery() {
        ScreenSettings settings = screens.get();
        return recoverable.getAsBoolean()
                && !settings.pinPad()
                && !settings.login().label(FORGOT).isEmpty();
    }

    public boolean asksToRemember() {
        return remembering.getAsBoolean();
    }

    private Optional<DialogSpec.Input> remember(Audience reader, ScreenSettings.Screen screen) {
        String label = screen.label(REMEMBER);
        if (!asksToRemember() || label.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new DialogSpec.Toggle(REMEMBER, text(reader, label)));
    }

    private List<DialogSpec.Button> loginButtons(Audience reader, ScreenSettings.Screen screen) {
        List<DialogSpec.Button> buttons = new ArrayList<>();
        buttons.add(new DialogSpec.Button(text(reader, screen.label("submit")), LOGIN));
        if (offersClaim()) {
            buttons.add(new DialogSpec.Button(text(reader, screen.label(CLAIM)), CLAIM));
        }
        if (offersRecovery()) {
            buttons.add(new DialogSpec.Button(text(reader, screen.label(FORGOT)), FORGOT));
        }
        buttons.add(new DialogSpec.Button(text(reader, screen.label(CANCEL)), CANCEL));
        return List.copyOf(buttons);
    }

    private List<DialogSpec.Button> buttons(Audience reader, ScreenSettings.Screen screen, String submit) {
        return List.of(
                new DialogSpec.Button(text(reader, screen.label("submit")), submit),
                new DialogSpec.Button(text(reader, screen.label(CANCEL)), CANCEL));
    }

    Component text(Audience reader, String written, TagResolver... resolvers) {
        if (written.startsWith(KEY_MARK)) {
            String path = written.substring(KEY_MARK.length());
            return messages.render(reader, MessageKey.of(path, path), resolvers);
        }
        return MiniMessage.miniMessage()
                .deserialize(styler.tokens(written, messages.localeOf(reader)), TagResolver.resolver(resolvers));
    }
}
