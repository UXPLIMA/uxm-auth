package com.uxplima.auth.paper.adapter.inbound.screen;

import org.bukkit.entity.Player;

@FunctionalInterface
public interface FormAnswers {

    void answer(Player player, String action, ScreenAnswers.Answer answer);
}
