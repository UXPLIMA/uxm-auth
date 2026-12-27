package com.uxplima.auth.velocity.adapter.outbound.limbo;

import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.ScheduledExecutorService;

import com.uxplima.auth.adapter.outbound.AuthSettings;
import com.velocitypowered.api.command.CommandMeta;
import com.velocitypowered.api.proxy.Player;
import org.slf4j.Logger;

public interface LimboKit {

    Room open(
            Object factory,
            Path folder,
            AuthSettings.Network settings,
            Collection<CommandMeta> commands,
            Logger logger);

    interface Room {

        void spawn(Player player, Guest guest);
    }

    interface Guest {

        void arrive(Inside inside);

        void said(String line);

        void moved(double x, double y, double z);

        void looked(float yaw, float pitch);

        void left();
    }

    interface Inside {

        void stopFalling();

        void stand(AuthSettings.Spot spot);

        ScheduledExecutorService loop();

        void leave();

        void draw(BufferedImage picture);
    }
}
