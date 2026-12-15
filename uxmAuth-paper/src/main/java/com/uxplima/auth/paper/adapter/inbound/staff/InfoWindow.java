package com.uxplima.auth.paper.adapter.inbound.staff;

import java.util.List;

import org.bukkit.entity.Player;

import net.kyori.adventure.text.Component;

import com.uxplima.auth.application.staff.AccountInfo;

@FunctionalInterface
public interface InfoWindow {

    InfoWindow NONE = (viewer, view, lines) -> false;

    boolean show(Player viewer, AccountInfo.View view, List<Component> lines);

    default InfoWindow orElse(InfoWindow other) {
        return (viewer, view, lines) -> show(viewer, view, lines) || other.show(viewer, view, lines);
    }
}
