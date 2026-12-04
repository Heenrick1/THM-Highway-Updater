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
 * Login works two ways, like the Mineflayer Elytra Mapper (MIT) does it:
 *  - right after a fresh connection (first join or a reconnect) the bot types the login command once by
 *    itself, about a second after spawning, without waiting for the server to ask. Some servers only show
 *    the "please /login" prompt as a title or before the chat is ready, so waiting for it can miss it.
 *  - as a backup, a chat line asking to /login is still answered (up to auth-max-tries times).
 * Both use the user's own password, and both work whether or not the bot is about to start. A proxy server
 * switch (spawn lobby portal) keeps the same connection, so it does not log in again.
 * The bot never registers: when the server asks to /register (a new account), it tells the user to register
 * by hand and does not start. If the server never asks, the bot starts anyway (premium accounts or
 * already-authenticated sessions).
 *
 * Reconnects: the first join of a game session starts the bot when autostart=true. Every later join (after the
 * connection dropped and something like Meteor's auto-reconnect rejoined) starts it again when
 * autostart-on-reconnect=true, but only if the bot was running (or about to start) when the connection dropped.
 * It is not restarted after it stopped on purpose (finished or fatal error) or was switched off by hand.
 * A join on the same network connection (the spawn lobby portals moving us to another server behind the
 * proxy) is not a reconnect: whatever was running or armed simply carries on.
 */
public final class Autostart {
    private boolean armed, authed;
    /** Already told the user (this join) that they must register by hand / that the password is empty? */
    private boolean registerWarned, passwordWarned;
    /** Has this game session joined a server before? (false = this is the first join after launching) */
    private boolean joinedBefore;
    /** Was the bot running, or about to start, when the last connection ended? */
    private boolean resume;
    /** The network connection of the last join, to tell a proxy server switch from a real reconnect. */
    private Object lastConnection;
    /** Set by HighwayBot right before it disconnects on purpose, so the next join does not restart it. */
    private static volatile boolean stoppedOnPurpose;

    /** Called by HighwayBot when it ends the run itself (finished, or a fatal error) and disconnects. */
    public static void stoppedOnPurpose() {
        stoppedOnPurpose = true;
    }

    private int ticks, replyAt = -1, tries;
    /** Ticks since this join, counted whether or not the bot is armed (login does not depend on autostart). */
    private int joinTicks;
    /** Tick (of joinTicks) at which to type the login command by itself; -1 = not planned. */
    private int proactiveLoginAt = -1;
    /** Ticks after a fresh connection before the bot types /login by itself (20 ticks = 1 s, as the Mapper). */
    private static final int PROACTIVE_LOGIN_DELAY_TICKS = 20;
    private String pendingCmd;
    private final SpawnPortals portals = new SpawnPortals();

    @EventHandler
    private void onJoin(GameJoinedEvent event) {
        Cfg.load();
        Object connection = mc.getConnection() != null ? mc.getConnection().getConnection() : null;
        boolean newConnection = !joinedBefore || connection == null || connection != lastConnection;
        // a real disconnect or kick always ends the network connection, and the rejoin makes a new one; the proxy
        // switching us to another server (lobby portals) keeps the same connection
        ThmBotAddon.LOG.info("[thm] joined: {}", newConnection ? "new connection (fresh login or reconnect) - lobby walk from portal 1"
            : "same connection (server switch) - keeping portal progress");
        if (!joinedBefore) {
            armed = Cfg.autostart;
        } else if (connection != null && connection == lastConnection) {
            armed = armed || resume; // same connection, other server (spawn lobby portal): carry on
        } else {
            armed = Cfg.autostartOnReconnect && resume;
            if (armed) ChatUtils.info("[THM Bot] reconnected - turning the bot back on in a few seconds (autostart-on-reconnect)");
        }
        joinedBefore = true;
        lastConnection = connection;
        resume = false;
        stoppedOnPurpose = false;
        authed = !Cfg.autoLogin;
        ticks = 0;
        joinTicks = 0;
        replyAt = -1;
        // log in by itself once per real connection; a proxy server switch keeps the login
        proactiveLoginAt = newConnection && Cfg.autoLogin && !Cfg.loginPassword.isEmpty() ? PROACTIVE_LOGIN_DELAY_TICKS : -1;
        tries = 0;
        registerWarned = false;
        passwordWarned = false;
        pendingCmd = null;
        portals.onJoin(newConnection);
    }

    @EventHandler
    private void onLeft(GameLeftEvent event) {
        HighwayBot bot = Modules.get().get(HighwayBot.class);
        boolean running = bot != null && bot.isActive();
        resume = !stoppedOnPurpose && (running || armed);
        // a run cannot carry on after a disconnect (new world, new position): switch it off so it starts clean
        if (running) bot.toggle();
        armed = false;
        pendingCmd = null;
        proactiveLoginAt = -1;
    }

    @EventHandler
    private void onMessage(ReceiveMessageEvent event) {
        // ignores our own notices, so a notice we print can never trigger this handler again
        ChatFilter.handle(event.getMessage().getString(), this::onChatLine);
    }

    private void onChatLine(String line) {
        String t = line.toLowerCase(Locale.ROOT);

        // the lobby's "Please enter the server through the portal": we are in the lobby, so the portal walk
        // must be done (again) before the bot can fly, even if we thought it was done already
        // (player chat starts with "<name>", so a player typing the same words does not trigger it)
        if (t.contains("enter the server through the portal") && !t.trim().startsWith("<") && !ChatFilter.isWhisper(line) && (armed || botRunning())) {
            if (portals.backInLobby()) {
                HighwayBot bot = Modules.get().get(HighwayBot.class);
                if (bot != null && bot.isActive()) {
                    bot.toggle();
                    ChatUtils.info("[THM Bot] back in the spawn lobby - walking through the portals again, then starting");
                }
                armed = true;
            }
        }

        if (!Cfg.autoLogin || authed) return;
        // login prompts come from the server, never from players (public chat "<name> ..." or whispers)
        if (t.trim().startsWith("<") || ChatFilter.isWhisper(line)) return;

        // asked to register only (a new account): the bot never registers by itself, so stop and tell the user
        if (t.contains("/register") && !t.contains("/login")) {
            if (!registerWarned) {
                registerWarned = true;
                ChatUtils.warning("[THM Bot] This account is not registered on the server yet. The bot does not register"
                    + " for you. Type /register yourself (with the password you want), then put that same password in the"
                    + " THM Bot tab (Server login > password) and turn the bot on again. Not starting.");
            }
            armed = false;
            pendingCmd = null;
            proactiveLoginAt = -1;
            return;
        }
        if (Cfg.loginPassword.isEmpty()) {
            if (t.contains("/login") && !passwordWarned) {
                passwordWarned = true;
                ChatUtils.warning("[THM Bot] The server wants /login but your password is empty. Type it in the THM Bot"
                    + " tab (Server login > password), or log in by hand. Not starting.");
            }
            if (t.contains("/login")) { armed = false; pendingCmd = null; }
            return;
        }

        // success lines from the usual auth plugins
        if (t.contains("successfully logged in") || t.contains("successfully registered")
            || t.contains("login successful") || t.contains("you have been logged in")
            || t.contains("registration successful") || t.contains("successful login")) {
            authed = true;
            pendingCmd = null;
            proactiveLoginAt = -1;
            return;
        }
        // wrong password / already registered: do not keep hammering with the same thing
        if (t.contains("wrong password") || t.contains("incorrect password") || t.contains("invalid password")) {
            tries = Cfg.authMaxTries;
            pendingCmd = null;
            proactiveLoginAt = -1;
            return;
        }

        if (!t.contains("/login") || tries >= Cfg.authMaxTries) return;
        String cmd = String.format(Cfg.loginCommand, Cfg.loginPassword);

        pendingCmd = cmd;
        replyAt = joinTicks + Cfg.authReplyDelayTicks;
        proactiveLoginAt = -1; // the prompt-driven reply below replaces the planned one, so it is not typed twice
    }

    /** Types the login command and counts the try. Never logs or prints the command (it holds the password). */
    private void sendLogin(String cmd) {
        ChatUtils.sendPlayerMsg(cmd, false);
        tries++;
    }

    private static boolean botRunning() {
        HighwayBot bot = Modules.get().get(HighwayBot.class);
        return bot != null && bot.isActive();
    }

    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (mc.player == null || mc.level == null) return;
        joinTicks++;

        // login runs even when the bot is not about to start (autostart off): the account still needs it
        if (!authed && proactiveLoginAt >= 0 && joinTicks >= proactiveLoginAt && pendingCmd == null) {
            proactiveLoginAt = -1;
            if (tries < Cfg.authMaxTries) {
                ThmBotAddon.LOG.info("[thm] fresh connection - typing the login command once without waiting for a prompt");
                sendLogin(String.format(Cfg.loginCommand, Cfg.loginPassword));
            }
        }
        if (pendingCmd != null && joinTicks >= replyAt) {
            String cmd = pendingCmd;
            pendingCmd = null;
            sendLogin(cmd);
        }

        if (!armed) return;
        ticks++;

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
