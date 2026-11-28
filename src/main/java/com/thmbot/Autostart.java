package com.thmbot;

import meteordevelopment.meteorclient.events.game.GameJoinedEvent;
import meteordevelopment.meteorclient.events.game.GameLeftEvent;
import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.orbit.EventHandler;

import java.util.Locale;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Headless support: logs in (cracked/offline-mode servers) and switches the bot on by itself after joining.
 *
 * Login is driven by what the server says: a chat line asking to /register is answered with the register
 * command, one asking to /login with the login command. If the server never asks, the bot starts anyway
 * (premium accounts or already-authenticated sessions).
 */
public final class Autostart {
    private boolean armed, authed;
    private int ticks, replyAt = -1, tries;
    private String pendingCmd;
    private final SpawnPortals portals = new SpawnPortals();

    @EventHandler
    private void onJoin(GameJoinedEvent event) {
        Cfg.load();
        armed = Cfg.autostart;
        authed = !Cfg.autoLogin;
        ticks = 0;
        replyAt = -1;
        tries = 0;
        pendingCmd = null;
        portals.onJoin();
    }

    @EventHandler
    private void onLeft(GameLeftEvent event) {
        armed = false;
        pendingCmd = null;
    }

    @EventHandler
    private void onMessage(ReceiveMessageEvent event) {
        if (!Cfg.autoLogin || authed || Cfg.loginPassword.isEmpty()) return;
        String t = event.getMessage().getString().toLowerCase(Locale.ROOT);

        // success lines from the usual auth plugins
        if (t.contains("successfully logged in") || t.contains("successfully registered")
            || t.contains("login successful") || t.contains("you have been logged in")
            || t.contains("registration successful") || t.contains("successful login")) {
            authed = true;
            pendingCmd = null;
            return;
        }
        // wrong password / already registered: do not keep hammering with the same thing
        if (t.contains("wrong password") || t.contains("incorrect password") || t.contains("invalid password")) {
            tries = Cfg.authMaxTries;
            return;
        }

        String cmd = null;
        if (t.contains("/register") || t.contains("register ")) {
            if (t.contains("/register")) cmd = String.format(Cfg.registerCommand, Cfg.loginPassword, Cfg.loginPassword);
        }
        if (cmd == null && t.contains("/login")) cmd = String.format(Cfg.loginCommand, Cfg.loginPassword);
        if (cmd == null || tries >= Cfg.authMaxTries) return;

        pendingCmd = cmd;
        replyAt = ticks + Cfg.authReplyDelayTicks;
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (!armed || mc.player == null || mc.level == null) return;
        ticks++;

        if (pendingCmd != null && ticks >= replyAt) {
            ChatUtils.sendPlayerMsg(pendingCmd, false);
            pendingCmd = null;
            tries++;
        }

        // starts once logged in; if the server never asked for auth, start after the normal wait
        boolean waited = ticks >= Cfg.joinWaitTicks + 100;
        if (!waited || pendingCmd != null) return;
        portals.tick();
        if (portals.finished()) {
            armed = false;
            HighwayBot bot = Modules.get().get(HighwayBot.class);
            if (bot != null && !bot.isActive()) bot.toggle();
        }
    }
}
