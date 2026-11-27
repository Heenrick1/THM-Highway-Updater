package com.thmbot;

import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/** Headless support: logs in and switches the bot on by itself after joining a server. */
public final class Autostart {
    private boolean armed;
    private int ticks;

    @EventHandler
    private void onJoin(GameJoinedEvent event) {
        Cfg.load();
        armed = Cfg.autostart;
        ticks = 0;
    }

    @EventHandler
    private void onLeft(GameLeftEvent event) {
        armed = false;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!armed || mc.player == null || mc.level == null) return;
        ticks++;
        if (ticks == Cfg.joinWaitTicks && !Cfg.loginPassword.isEmpty()) {
            ChatUtils.sendPlayerMsg("/login " + Cfg.loginPassword, false);
        }
        if (ticks >= Cfg.joinWaitTicks + 100) {
            armed = false;
            HighwayBot bot = Modules.get().get(HighwayBot.class);
            if (bot != null && !bot.isActive()) bot.toggle();
        }
    }
}
