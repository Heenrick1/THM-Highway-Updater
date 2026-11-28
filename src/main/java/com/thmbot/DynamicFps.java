package com.thmbot;

import net.fabricmc.loader.api.FabricLoader;

import java.lang.reflect.Method;

/**
 * Turns the Dynamic FPS mod off while the bot runs, and back on when it stops.
 *
 * Dynamic FPS slows the game down when the window is not focused, minimized or idle: fewer frames, lower
 * graphics (which can lower the render distance) and muted sound. The bot usually runs in the background,
 * so it would always be in that slowed-down state.
 *
 * We do exactly what Dynamic FPS's own "Disable Dynamic FPS (Toggle)" key does, through reflection (so the
 * bot still works without the mod installed and does not have to be compiled against it):
 *   dynamic_fps.impl.DynamicFPSMod.toggleDisabled() / disabledByUser()
 * That switch only lives in memory, so nothing in the player's Dynamic FPS config file is changed.
 */
public final class DynamicFps {
    private DynamicFps() {}

    public static final String MOD_ID = "dynamic_fps";
    private static final String[] CLASS_NAMES = { "dynamic_fps.impl.DynamicFPSMod", "dynamicfps.DynamicFPSMod" };

    /** True while the bot has Dynamic FPS turned off (so we know to turn it back on). */
    private static boolean turnedOffByUs;

    private static boolean looked;
    private static Method disabledByUser, toggleDisabled;

    public static boolean installed() {
        return FabricLoader.getInstance().isModLoaded(MOD_ID);
    }

    /** Installed, and we found the switch we need inside it. */
    public static boolean controllable() {
        find();
        return disabledByUser != null && toggleDisabled != null;
    }

    /**
     * Turns Dynamic FPS off if it is installed and on.
     * @return a line for chat, or null when there is nothing to say (mod not installed)
     */
    public static String turnOff() {
        if (!installed()) return null;
        if (!controllable()) return "could not turn Dynamic FPS off (different version?) - turn it off yourself, see the README";
        try {
            if ((boolean) disabledByUser.invoke(null)) return "Dynamic FPS was already turned off";
            toggleDisabled.invoke(null);
            turnedOffByUs = true;
            return "turned Dynamic FPS off while the bot runs (it comes back on when the bot stops)";
        } catch (ReflectiveOperationException | RuntimeException | LinkageError e) {
            return "could not turn Dynamic FPS off (" + e + ") - turn it off yourself, see the README";
        }
    }

    /** Turns Dynamic FPS back on, but only if we were the ones who turned it off and nobody turned it on since. */
    public static void restore() {
        if (!turnedOffByUs) return;
        turnedOffByUs = false;
        try {
            if ((boolean) disabledByUser.invoke(null)) toggleDisabled.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException | LinkageError ignored) {}
    }

    private static void find() {
        if (looked) return;
        looked = true;
        if (!installed()) return;
        for (String name : CLASS_NAMES) {
            try {
                Class<?> c = Class.forName(name);
                Method by = c.getMethod("disabledByUser");
                Method toggle = c.getMethod("toggleDisabled");
                if (by.getReturnType() != boolean.class) continue;
                disabledByUser = by;
                toggleDisabled = toggle;
                return;
            } catch (ReflectiveOperationException | LinkageError ignored) {}
        }
    }
}
