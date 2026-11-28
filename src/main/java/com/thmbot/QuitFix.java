package com.thmbot;

import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.orbit.EventHandler;

import java.util.Properties;

/**
 * Makes "Quit Game" really close the game.
 *
 * Baritone keeps a few background threads running (its world cache, "pool-4-thread-N") that never stop on their
 * own. Java only ends when every such thread has stopped, so after Minecraft has finished saving and closed its
 * window the process kept running until Minecraft's shutdown watchdog killed it about 15 seconds later (and wrote
 * a "Client shutdown from post-main" crash report).
 *
 * This watches the game's main ("Render") thread from a background thread. When the main thread has ended,
 * Minecraft is completely done (everything is saved), so the process is ended right away.
 * Turn it off with force-exit-on-quit=false.
 */
public final class QuitFix {
    private static final long GRACE_MS = 1000;      // let any last log lines be written
    private static final long HALT_AFTER_MS = 4000; // if a normal exit gets stuck, end the process hard

    private boolean started;

    /** Runs on the game's main thread, so the first tick tells us which thread that is. */
    @EventHandler
    private void onTick(TickEvent.Post event) {
        if (started) return;
        started = true;
        Thread main = Thread.currentThread();
        Thread watcher = new Thread(() -> watch(main), "thm-bot-quit-fix");
        watcher.setDaemon(true); // never keeps the game alive itself
        watcher.start();
    }

    private static void watch(Thread main) {
        try {
            main.join(); // returns once Minecraft has finished shutting down
            Thread.sleep(GRACE_MS);
        } catch (InterruptedException e) {
            return;
        }
        if (!enabled()) return;

        ThmBotAddon.LOG.info("[thm] game closed but background threads (Baritone) are still running: ending the process");
        Thread halter = new Thread(() -> {
            try { Thread.sleep(HALT_AFTER_MS); } catch (InterruptedException ignored) {}
            Runtime.getRuntime().halt(0);
        }, "thm-bot-quit-fix-halt");
        halter.setDaemon(true);
        halter.start();
        System.exit(0);
    }

    private static boolean enabled() {
        try {
            Properties p = Cfg.readForEditing();
            return !"false".equalsIgnoreCase(p.getProperty("force-exit-on-quit", "true").trim());
        } catch (Throwable t) {
            return true;
        }
    }
}
