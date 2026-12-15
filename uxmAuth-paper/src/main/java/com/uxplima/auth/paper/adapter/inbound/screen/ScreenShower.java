package com.uxplima.auth.paper.adapter.inbound.screen;

import net.kyori.adventure.audience.Audience;

public interface ScreenShower {

    void show(Audience who, DialogSpec spec);

    void close(Audience who);
}
