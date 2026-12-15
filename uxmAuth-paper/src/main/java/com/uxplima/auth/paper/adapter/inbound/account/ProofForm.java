package com.uxplima.auth.paper.adapter.inbound.account;

import java.util.function.Consumer;

import org.bukkit.entity.Player;

import com.uxplima.auth.application.message.Keys;

@FunctionalInterface
public interface ProofForm {

    ProofForm NONE = (player, title, field, answer) -> {};

    void show(Player player, Keys title, Keys field, Consumer<String> answer);
}
