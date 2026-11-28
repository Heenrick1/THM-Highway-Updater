package com.thmbot;

import meteordevelopment.meteorclient.MeteorClient;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

/**
 * Remembers when each highway was last updated, so the bot does not go back to it for
 * highway-cooldown-minutes (default 60). Saved to .minecraft/meteor-client/thm-bot/highway-cooldowns.properties
 * so it survives restarts and reconnects. Keys are the THM API road keys ("N", "DugNE", ...), values are
 * Unix milliseconds.
 *
 * A highway counts as updated when this bot finishes it, or when the THM API shows another player working on it
 * (the API has no "last updated" time, so a live worker's heartbeat is the best sign that someone updated it).
 */
public final class Cooldowns {
    private Cooldowns() {}

    private static final Map<String, Long> LAST = new HashMap<>();
    private static boolean loaded;

    public static Path file() {
        return MeteorClient.FOLDER.toPath().resolve("thm-bot").resolve("highway-cooldowns.properties");
    }

    private static void ensureLoaded() {
        if (loaded) return;
        loaded = true;
        Path f = file();
        if (!Files.exists(f)) return;
        Properties p = new Properties();
        try (InputStream in = Files.newInputStream(f)) {
            p.load(in);
        } catch (IOException | IllegalArgumentException e) {
            ThmBotAddon.LOG.warn("could not read {} ({})", f, e.toString());
            return;
        }
        for (String k : p.stringPropertyNames()) {
            try { LAST.put(k, Long.parseLong(p.getProperty(k).trim())); } catch (NumberFormatException ignored) {}
        }
    }

    /** Records that this highway was updated at the given time (keeps the newest time) and saves the file. */
    public static synchronized void mark(String key, long whenMs) {
        ensureLoaded();
        Long old = LAST.get(key);
        if (old != null && old >= whenMs) return;
        LAST.put(key, whenMs);
        save();
    }

    /** Milliseconds until this highway may be picked again, 0 if it may be picked now. */
    public static synchronized long remainingMs(String key, long nowMs) {
        ensureLoaded();
        if (Cfg.highwayCooldownMs <= 0) return 0;
        Long t = LAST.get(key);
        if (t == null) return 0;
        return Math.max(0, t + Cfg.highwayCooldownMs - nowMs);
    }

    private static void save() {
        // forget entries older than a day so the file stays small
        long cutoff = System.currentTimeMillis() - 24L * 3_600_000L;
        LAST.values().removeIf(t -> t < cutoff);
        Properties p = new Properties();
        for (Map.Entry<String, Long> e : LAST.entrySet()) p.setProperty(e.getKey(), String.valueOf(e.getValue()));
        Path f = file();
        try {
            Files.createDirectories(f.getParent());
            Path tmp = f.resolveSibling(f.getFileName() + ".tmp");
            try (OutputStream out = Files.newOutputStream(tmp)) {
                p.store(out, "THM Bot: when each highway was last updated (Unix ms). Safe to delete.");
            }
            Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            ThmBotAddon.LOG.warn("could not save {} ({})", f, e.toString());
        }
    }

    /** "12 min" / "1 h 5 min" for chat messages. */
    public static String pretty(long ms) {
        long min = Math.max(1, (ms + 59_999) / 60_000);
        return min >= 60 ? (min / 60) + " h " + (min % 60) + " min" : min + " min";
    }
}
