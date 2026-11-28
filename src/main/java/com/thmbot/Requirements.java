package com.thmbot;

import meteordevelopment.meteorclient.pathing.PathManagers;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.*;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Startup checks: everything the bot needs before it can fly, checked in one go when the module is turned on.
 *
 *   ERROR   = the bot cannot work like this; it does not start.
 *   WARNING = it will start, but something will probably go wrong or be skipped.
 *
 * Minecraft, Java and Meteor Client versions are not checked here: Fabric already refuses to launch the game
 * when those are wrong (see "depends" in fabric.mod.json) and names the problem on its error screen.
 */
public final class Requirements {
    private Requirements() {}

    public record Result(List<String> errors, List<String> warnings) {
        public boolean ok() { return errors.isEmpty(); }
    }

    /** VolytraFly settings the bot changes, by internal name. */
    private static final String[] VOLYTRA_SETTINGS = {
        "autohighway", "highway-direction", "elytra-replace", "replace-durability",
        "chest-swap", "auto-take-off", "no-crash", "auto-pilot"
    };

    private static final Set<String> DIR_NAMES = new HashSet<>();
    static { for (Highway.Dir d : Highway.Dir.values()) DIR_NAMES.add(d.name()); }

    /** Call after Cfg.load(), with the player in a world. */
    public static Result check() {
        List<String> err = new ArrayList<>(), warn = new ArrayList<>();
        checkSettingsFile(err, warn);
        checkVolytra(err, warn);
        checkElytras(err, warn);
        checkMods(warn);
        return new Result(err, warn);
    }

    // ── thm-bot.properties ──────────────────────────────────────────────────
    private static void checkSettingsFile(List<String> err, List<String> warn) {
        err.addAll(Cfg.problems);
        for (String k : Cfg.unknownKeys) warn.add("unknown setting \"" + k + "\" in thm-bot.properties (typo?) - it is ignored");
        if (!Cfg.missingKeys.isEmpty())
            warn.add("thm-bot.properties is from an older version (missing: " + String.join(", ", Cfg.missingKeys)
                + "). Defaults are used. Delete the file once to get the new settings written into it.");

        if (Cfg.highway != null && !Cfg.isAuto() && Highway.parse(Cfg.highway) == null)
            err.add("highway=" + Cfg.highway + " is not a highway. Use N S E W NE NW SE SW, " + Cfg.gotoDugPrefix
                + " in front for a dug one (e.g. " + Cfg.gotoDugPrefix + "NE), or auto");
        optionalBool(err, "dug", Cfg.dug);
        optionalBool(err, "obsidian", Cfg.obsidian);
        optionalBool(err, "flip-east-west", Cfg.flipEastWest);
        optionalBool(err, "send-goto", Cfg.sendGoto);

        boolean sendGoto = Cfg.sendGoto == null || Boolean.parseBoolean(Cfg.sendGoto);
        if ((sendGoto || Cfg.pickAtStart() || Cfg.autoNext) && Cfg.kitbot != null && Cfg.kitbot.isBlank())
            err.add("kitbot= is empty but the bot needs it for $goto / $update");

        if (Cfg.isAuto() || Cfg.autoNext || Cfg.askApiAtStart) {
            if (Cfg.apiUrl.isEmpty()) {
                if (Cfg.isAuto()) err.add("highway=auto needs api-url (the THM API address)");
                else warn.add("api-url is empty: the bot cannot ask the THM API, so it flies highway=" + Cfg.highway
                    + (Cfg.autoNext ? " and stops after it" : ""));
            }
            if (Cfg.autoModes.isEmpty()) err.add("auto-modes is empty (use pave,dug)");
            for (String m : Cfg.autoModes)
                if (!m.equalsIgnoreCase("pave") && !m.equalsIgnoreCase("dug"))
                    err.add("auto-modes has \"" + m + "\" - only pave and dug are allowed");
            if (Cfg.autoOrder.isEmpty()) err.add("auto-order is empty (use N,NE,E,SE,S,SW,W,NW)");
            for (String o : Cfg.autoOrder)
                if (!DIR_NAMES.contains(o.toUpperCase(Locale.ROOT)))
                    err.add("auto-order has \"" + o + "\" - use N S E W NE NW SE SW");
            if (Cfg.completeFraction <= 0 || Cfg.completeFraction > 1)
                err.add("complete-fraction=" + Cfg.completeFraction + " must be between 0 and 1 (e.g. 0.999)");
        }

        if (Cfg.autoLogin && Cfg.loginPassword.isEmpty())
            err.add("auto-login=true but no login-password could be made or read");

        if (Cfg.elytraTossAt >= Cfg.elytraSwapAt)
            warn.add("elytra-toss-at (" + Cfg.elytraTossAt + ") should be lower than elytra-swap-at (" + Cfg.elytraSwapAt + ")");
        if (Cfg.updateEveryTicks <= 0) err.add("update-every-minutes must be 1 or more");
        if (Cfg.fpsLimit != 0 && (Cfg.fpsLimit < 10 || Cfg.fpsLimit > 260))
            err.add("fps-limit=" + Cfg.fpsLimit + " must be between 10 and 260 (or 0 to leave your own Max Framerate alone)");
        else if (Cfg.fpsLimit != 0 && Cfg.fpsLimit < 30)
            warn.add("fps-limit=" + Cfg.fpsLimit + " is low - flying may get less smooth. 30 or more is safer");
        if (Cfg.chatDelayTicks < 10) warn.add("chat-delay-ticks=" + Cfg.chatDelayTicks + " is very low - the server may kick you for spam");

        // keep-items: names must be real items, or that item gets thrown away
        Set<String> items = new HashSet<>();
        for (Item it : BuiltInRegistries.ITEM) items.add(BuiltInRegistries.ITEM.getKey(it).getPath());
        for (String k : Cfg.keepItems)
            if (!items.contains(k.toLowerCase(Locale.ROOT).replace("minecraft:", "")))
                warn.add("keep-items has \"" + k + "\", which is not an item name (example: firework_rocket)");
        if (!Cfg.keepItems.contains("elytra")) err.add("keep-items must contain elytra, or the bot throws its spare elytras away");
    }

    private static void optionalBool(List<String> err, String key, String value) {
        if (value != null && !value.equalsIgnoreCase("true") && !value.equalsIgnoreCase("false"))
            err.add(key + "=" + value + " should be true or false");
    }

    // ── VolytraFly ──────────────────────────────────────────────────────────
    private static void checkVolytra(List<String> err, List<String> warn) {
        Module vf = Modules.get().get("volytra-fly");
        if (vf == null) {
            err.add("VolytraFly is not installed. Put the VolytraFly jar in your mods folder, or use the all-in-one jar");
            return;
        }
        List<String> missing = new ArrayList<>();
        for (String name : VOLYTRA_SETTINGS) if (vf.settings.get(name) == null) missing.add(name);
        String engineSetting = Cfg.engineHighwayMode ? "autohighway" : "auto-pilot";
        if (missing.contains(engineSetting))
            err.add("VolytraFly has no \"" + engineSetting + "\" setting, so the bot cannot make it fly (different VolytraFly version?)");
        if (Cfg.engineHighwayMode && missing.contains("highway-direction"))
            err.add("VolytraFly has no \"highway-direction\" setting (different VolytraFly version?)");
        missing.remove(engineSetting);
        missing.remove("highway-direction");
        if (!missing.isEmpty())
            warn.add("VolytraFly settings not found, they will be skipped: " + String.join(", ", missing));

        if (Cfg.engineHighwayMode) checkOption(vf, "highway-direction", "AwayFromCentre", err, true);
        checkOption(vf, "chest-swap", "Always", warn, false);
    }

    /** Checks that an option setting accepts a value, without changing what it is set to. */
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static void checkOption(Module vf, String name, String option, List<String> out, boolean needed) {
        Setting s = vf.settings.get(name);
        if (s == null) return;
        Object before = s.get();
        boolean ok;
        try { ok = s.parse(option); } catch (RuntimeException e) { ok = false; }
        try { s.set(before); } catch (RuntimeException ignored) {}
        if (!ok) out.add("VolytraFly \"" + name + "\" has no option \"" + option + "\""
            + (needed ? " - the bot needs it to pick the flight direction" : " - it will be skipped"));
    }

    // ── elytras ───────────────────────────────────────────────────────────
    private static void checkElytras(List<String> err, List<String> warn) {
        int elytras = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.getItem() == Items.ELYTRA && HighwayBot.elytraLeft(s) > Cfg.elytraSwapAt) elytras++;
        }
        ItemStack worn = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        if (worn.getItem() == Items.ELYTRA && HighwayBot.elytraLeft(worn) > Cfg.elytraSwapAt) elytras++;

        if (elytras == 0) {
            if (Cfg.kitBots.isEmpty()) err.add("no usable elytra (worn or in inventory) and kit-bots is empty, so the bot cannot get any");
            else warn.add("no usable elytra yet - the bot will try shulkers, your ender chest and then " + String.join(", ", Cfg.kitBots));
        } else if (elytras < Cfg.elytraWantAtStart) {
            warn.add("only " + elytras + " usable elytra (elytra-want-at-start=" + Cfg.elytraWantAtStart + ") - the bot will try to get more first");
        }
    }

    // ── other mods ──────────────────────────────────────────────────────────
    private static void checkMods(List<String> warn) {
        if (DynamicFps.installed()) {
            if (!Cfg.dynamicFpsOff)
                warn.add("Dynamic FPS is installed and dynamic-fps-off=false: when the game is in the background it slows down. "
                    + "Set dynamic-fps-off=true, or press its \"Disable Dynamic FPS\" key yourself");
            else if (!DynamicFps.controllable())
                warn.add("Dynamic FPS is installed but the bot cannot switch it off (different version?). Turn it off yourself: "
                    + "Mods > Dynamic FPS > untick Enable, or set \"enabled\": false in config/dynamic_fps.json");
        }
        if (Cfg.autostartOnReconnect) {
            Module reconnect = Modules.get().get("auto-reconnect");
            if (reconnect != null && !reconnect.isActive())
                warn.add("autostart-on-reconnect=true but Meteor's auto-reconnect module is off, so after a kick nothing rejoins the server (turn it on in the Misc category)");
        }
        if (Cfg.portalsEnabled) {
            String pm;
            try { pm = PathManagers.get().getName(); } catch (Throwable t) { pm = null; }
            if (pm == null || pm.toLowerCase(Locale.ROOT).contains("nop"))
                warn.add("Baritone is not installed: for the spawn portals the bot will just walk straight at them (spawn-portals=false turns this off)");
        }
        boolean anarchy = false;
        for (ModContainer c : FabricLoader.getInstance().getAllMods()) {
            String id = c.getMetadata().getId().toLowerCase(Locale.ROOT), name = c.getMetadata().getName().toLowerCase(Locale.ROOT);
            if (id.contains("anarchy") || name.contains("anarchy")) anarchy = true;
        }
        var server = mc.getCurrentServer();
        if (!anarchy && server != null && server.ip != null && server.ip.toLowerCase(Locale.ROOT).contains("6b6t"))
            warn.add("AnarchyMod does not seem to be installed - 6b6t needs it (from mod.6b6t.org)");
    }
}
