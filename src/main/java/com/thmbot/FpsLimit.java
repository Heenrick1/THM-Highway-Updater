package com.thmbot;

import net.minecraft.client.OptionInstance;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Sets Minecraft's "Max Framerate" to fps-limit (default 60) while the bot runs, and puts the player's own
 * value back when it stops.
 *
 * It also sets "Reduce FPS when" (inactivity FPS limit) to "Minimized" for the run: the default "AFK" drops
 * the game to a low frame rate after a minute without keyboard or mouse input, and a bot never touches them.
 * That option is reached by name, so on a Minecraft version without it this part is just skipped.
 *
 * Only the in-memory options change; we put them back before anything saves them.
 */
public final class FpsLimit {
    private FpsLimit() {}

    private static Integer oldLimit;
    private static Object oldInactivity;
    private static OptionInstance<Object> inactivityOption;

    /** @return a line for chat, or null when fps-limit=0 (leave it alone) */
    public static String apply(int fps) {
        if (fps <= 0 || mc.options == null) return null;
        StringBuilder msg = new StringBuilder();
        try {
            OptionInstance<Integer> limit = mc.options.framerateLimit();
            if (oldLimit == null) oldLimit = limit.get();
            limit.set(fps);
            msg.append("max framerate set to ").append(limit.get()).append(" FPS while the bot runs");
        } catch (RuntimeException | LinkageError e) {
            return "could not set the max framerate (" + e + ")";
        }
        try {
            OptionInstance<Object> inact = inactivityOption();
            if (inact != null) {
                Object minimized = enumConstant(inact.get(), "MINIMIZED");
                if (minimized != null && inact.get() != minimized) {
                    if (oldInactivity == null) oldInactivity = inact.get();
                    inact.set(minimized);
                    msg.append(" (and \"Reduce FPS when\" set to Minimized)");
                }
            }
        } catch (RuntimeException | LinkageError ignored) {}
        return msg.toString();
    }

    /** Puts back what the player had before apply(). */
    public static void restore() {
        if (mc.options == null) return;
        try {
            if (oldLimit != null) mc.options.framerateLimit().set(oldLimit);
        } catch (RuntimeException | LinkageError ignored) {}
        try {
            if (oldInactivity != null && inactivityOption != null) inactivityOption.set(oldInactivity);
        } catch (RuntimeException | LinkageError ignored) {}
        oldLimit = null;
        oldInactivity = null;
    }

    @SuppressWarnings("unchecked")
    private static OptionInstance<Object> inactivityOption() {
        if (inactivityOption != null) return inactivityOption;
        try {
            Object o = mc.options.getClass().getMethod("inactivityFpsLimit").invoke(mc.options);
            if (o instanceof OptionInstance<?> oi) inactivityOption = (OptionInstance<Object>) oi;
        } catch (ReflectiveOperationException | RuntimeException ignored) {}
        return inactivityOption;
    }

    private static Object enumConstant(Object sample, String name) {
        if (!(sample instanceof Enum<?> e)) return null;
        for (Object c : e.getDeclaringClass().getEnumConstants())
            if (((Enum<?>) c).name().equals(name)) return c;
        return null;
    }
}
