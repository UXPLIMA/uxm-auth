package com.uxplima.auth.paper.bootstrap;

import java.nio.file.Path;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import com.uxplima.auth.application.lane.HashingLane;
import com.uxplima.auth.application.staff.AccountInfo;
import com.uxplima.auth.application.staff.StaffAction;
import com.uxplima.auth.paper.adapter.inbound.command.Replies;
import com.uxplima.auth.paper.adapter.inbound.staff.InfoForm;
import com.uxplima.auth.paper.adapter.inbound.staff.InfoMenu;
import com.uxplima.auth.paper.adapter.inbound.staff.StaffDesk;
import com.uxplima.auth.paper.adapter.inbound.staff.StaffGate;
import com.uxplima.auth.paper.adapter.inbound.staff.StaffView;
import com.uxplima.uxmlib.bedrock.BedrockDetector;
import com.uxplima.uxmlib.bedrock.BedrockScreen;
import com.uxplima.uxmlib.common.Log;
import com.uxplima.uxmlib.gui.CatalogueWords;
import com.uxplima.uxmlib.gui.style.MenuSoundsFile;
import com.uxplima.uxmlib.menu.MenuBasics;
import com.uxplima.uxmlib.menu.Menus;
import com.uxplima.uxmlib.menu.binding.MenuBindings;
import com.uxplima.uxmlib.menu.render.ItemRenderer;
import com.uxplima.uxmlib.menu.render.MenuRenderer;
import com.uxplima.uxmlib.menu.runtime.MenuListener;
import com.uxplima.uxmlib.scheduler.Scheduler;
import com.uxplima.uxmlib.text.message.Messages;
import com.uxplima.uxmlib.text.style.Styler;

final class StaffGraph implements AutoCloseable {

    final StaffView view;

    private final Plugin plugin;
    private final Menus menus;
    private final MenuListener clicks;
    private final InfoMenu window;
    private final Messages messages;
    private final HashingLane lane;
    private final Replies replies;

    StaffGraph(
            Plugin plugin,
            Scheduler scheduler,
            Messages messages,
            Styler styler,
            AccountInfo info,
            HashingLane lane,
            Replies replies,
            Supplier<DateTimeFormatter> dates,
            Predicate<UUID> bedrock,
            Consumer<Runnable> afterReload) {
        this.plugin = Objects.requireNonNull(plugin, "plugin");
        this.messages = Objects.requireNonNull(messages, "messages");
        this.lane = Objects.requireNonNull(lane, "lane");
        this.replies = Objects.requireNonNull(replies, "replies");
        MenuBindings bindings = new MenuBindings();
        MenuRenderer renderer = new MenuRenderer(
                new ItemRenderer(new CatalogueWords(messages, styler), styler::theme, bindings.placeholders()),
                bindings.conditions());
        this.menus = Menus.builder(renderer, scheduler, bindings.lists())
                .openRegistries(bindings.actions(), bindings.conditions())
                .bedrock(BedrockDetector.forServer(plugin.getServer()), BedrockScreen.forServer(plugin.getServer()))
                .build();
        MenuBasics.register(bindings, menus);
        MenuSoundsFile sounds =
                MenuSoundsFile.read(plugin.getDataFolder().toPath().resolve("config.conf"), "menu.sounds");
        afterReload.accept(sounds::reload);
        this.clicks = MenuListener.builder(renderer, bindings.actions(), bindings.conditions(), scheduler, plugin)
                .feedback(sounds)
                .build();
        this.window = new InfoMenu(bindings, menus, messages, dates, this::reread);
        InfoForm form =
                new InfoForm(BedrockScreen.forServer(plugin.getServer()), bedrock, messages, scheduler, this::reread);
        this.view = new StaffView(info, lane, replies, messages, dates, form.orElse(window));
    }

    StaffDesk desk(
            StaffDesk.Cases cases,
            StaffDesk.Reach reach,
            Predicate<StaffAction> openInGame,
            StaffDesk.Witness witness) {
        return new StaffDesk(
                new StaffGate(openInGame, messages),
                cases,
                reach,
                lane,
                replies,
                messages,
                plugin.getLogger()::info,
                witness);
    }

    private void reread(Player viewer, String name) {
        var unused = view.info(viewer, name);
    }

    void start() {
        clicks.install();
        readWindows();
    }

    void readWindows() {
        Path folder = plugin.getDataFolder().toPath();
        window.read(folder, Log.of(plugin.getLogger()));
    }

    int windowsRead() {
        return window.isRead() ? 1 : 0;
    }

    @Override
    public void close() {
        clicks.uninstall();
        menus.shutdown();
    }
}
