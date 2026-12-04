package com.thmbot;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.WindowTabScreen;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.EnumSetting;
import meteordevelopment.meteorclient.settings.IntSetting;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.settings.SettingGroup;
import meteordevelopment.meteorclient.settings.Settings;
import meteordevelopment.meteorclient.settings.StringSetting;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.render.color.Color;
import net.minecraft.client.gui.screens.Screen;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.function.Function;

/**
 * The "THM Bot" tab at the top of Meteor's menu (Right Shift), next to Modules, Config, Baritone...
 * It shows the everyday settings from thm-bot.properties. Opening the tab reads the file, closing it writes
 * back only what you changed, so editing the file by hand keeps working too. Rarely used settings stay
 * file-only.
 */
public class ThmBotTab extends Tab {
    /**
     * Highway choices, named like kitbot's $goto: the 8 paved highways (NE...), the 8 dug ones (dugNE...),
     * or AUTO = always ask the THM API (no backup).
     */
    public enum HighwayChoice {
        N, NE, E, SE, S, SW, W, NW,
        DUG_N, DUG_NE, DUG_E, DUG_SE, DUG_S, DUG_SW, DUG_W, DUG_NW,
        AUTO;

        /** What goes in highway= (and after $goto): "NE", "dugNE" or "auto". */
        public String fileName() {
            if (this == AUTO) return "auto";
            boolean dug = name().startsWith("DUG_");
            return Highway.name(Highway.Dir.valueOf(dug ? name().substring(4) : name()), dug);
        }

        @Override public String toString() { return fileName(); }

        static HighwayChoice of(String text, boolean oldDugSetting) {
            if (text.trim().equalsIgnoreCase("auto")) return AUTO;
            Highway.Choice c = Highway.parse(text);
            if (c == null) return null;
            return valueOf((c.dug() || oldDugSetting ? "DUG_" : "") + c.dir().name());
        }
    }

    /** The old dug=true line from the file: shown as the dug highway, and cleared when the highway is saved. */
    private boolean oldDugSetting;

    private final Settings settings = new Settings();
    /** Every setting shown in the tab, with its key in the file and how its value is written there. */
    private final Map<String, Entry<?>> entries = new LinkedHashMap<>();

    private record Entry<T>(Setting<T> setting, Function<String, T> parse, Function<T, String> write) {
        void load(String text) {
            T v;
            try { v = parse.apply(text); } catch (RuntimeException e) { v = setting.getDefaultValue(); }
            if (v == null) v = setting.getDefaultValue();
            setting.set(v);
        }

        String value() { return write.apply(setting.get()); }
    }

    /** The values as they were when the tab was opened: only settings that differ from these are written. */
    private final Map<String, String> opened = new LinkedHashMap<>();

    public ThmBotTab() {
        super("THM Bot");

        SettingGroup run = settings.createGroup("Start and stop");
        bool(run, "autostart", "Start by itself", "Turn the bot on by itself a few seconds after you join a server.", true);
        bool(run, "autostart-on-reconnect", "Restart after reconnect",
            "If the connection drops while the bot is flying, start again after the client rejoins. Meteor's auto-reconnect module (Misc) does the rejoining.", true);
        bool(run, "disconnect-on-finish", "Disconnect when done", "Leave the server when the bot has finished or hit a problem it cannot fix.", true);
        bool(run, "quit-game-on-finish", "Close game when done", "Close Minecraft completely when the bot has finished or hit a problem it cannot fix.", true);
        bool(run, "force-exit-on-quit", "Close fast on Quit Game",
            "End the game process as soon as Minecraft has saved and closed, instead of hanging for about 15 seconds (Baritone's background threads keep it running).", true);

        SettingGroup login = settings.createGroup("Server login");
        bool(login, "auto-login", "Auto login", "Type /login with your password right after joining, and again if the server asks (cracked servers). It never registers for you: type /register yourself once on a new account.", true);
        Setting<String> pw = login.add(new StringSetting.Builder()
            .name("password")
            .description("Your server password, used for /login. Shown as stars. Must not be empty while Auto login is on.")
            .defaultValue("")
            .renderer(MaskedText.class)
            .build());
        entries.put("login-password", new Entry<>(pw, s -> s, s -> s.trim()));

        SettingGroup hw = settings.createGroup("Which highway");
        bool(hw, "ask-api-at-start", "Ask THM which highway",
            "When the bot starts, ask the THM website for an unfinished highway nobody is on. The highway below is only used if the website cannot be reached.", true);
        Setting<HighwayChoice> highway = hw.add(new EnumSetting.Builder<HighwayChoice>()
            .name("highway")
            .description("The highway to fly (or the backup if asking THM is on), written like kitbot's $goto: NE = paved NE, dugNE = dug NE. The bot sends \"$goto\" with exactly this name and scans the road as paved or dug to match. auto = always ask THM, no backup.")
            .defaultValue(HighwayChoice.NE)
            .build());
        entries.put("highway", new Entry<>(highway, s -> HighwayChoice.of(s, oldDugSetting), HighwayChoice::fileName));
        bool(hw, "obsidian", "Obsidian in the middle", "The paved highway has 3 obsidian in the middle (most do). Not used for dug highways.", true);
        bool(hw, "auto-next", "Go on to the next highway", "After finishing a highway, ask THM for the next unfinished one and fly that too.", true);
        integer(hw, "highway-cooldown-minutes", "Wait before same highway again",
            "Minutes to stay away from a highway after it was updated (by this bot, or someone else THM shows working on it). 0 = off.", 60, 0, 1440);
        bool(hw, "send-goto", "Ask kitbot to take me there", "Start by sending \"/w <kitbot> $goto <highway>\". Turn off if you already stand on the highway.", true);
        string(hw, "kitbot", "Kitbot name", "Name of the bot that answers $goto and $update.", "kitbot1");
        bool(hw, "follow-goto-in-chat", "Follow $goto from chat",
            "If you send kitbot a $goto yourself (e.g. /w kitbot1 $goto dugSE), the bot switches to that highway and its type (dug or paved) and waits for the teleport.", true);
        bool(hw, "flip-east-west", "Flip east and west", "Treat East as -X and West as +X (how the THM guide words the straight highways). Off = normal Minecraft directions.", false);

        SettingGroup friends = settings.createGroup("Kit bots and teleports");
        string(friends, "kit-bots", "Elytra kit bots", "Bots to ask for new elytras, separated by commas.", "LegionKits");
        string(friends, "tpa-allow", "Accept teleports from", "Players whose /tpa requests the bot accepts, separated by commas.", "kitbot1,LegionKits,LegionBackup");

        SettingGroup lobby = settings.createGroup("Spawn lobby");
        bool(lobby, "spawn-portals", "Walk through portals", "After logging in, walk through the nether portals of the spawn lobbies.", true);
        integer(lobby, "portal-count", "Number of portals", "How many lobby portals to walk through.", 2, 0, 10);
        integer(lobby, "portal-start-delay-seconds", "Wait before first portal",
            "Seconds to wait (after the 15 s join wait) before walking to the first portal.", 8, 0, 120);
        string(lobby, "portal-positions", "Portal positions",
            "Optional. Where each portal is, as x y z from the F3 screen, separated by ; (e.g. 12 64 -30; 5 70 18). Empty = walk to the nearest portal.", "");

        SettingGroup perf = settings.createGroup("Performance");
        bool(perf, "dynamic-fps-off", "Turn off Dynamic FPS", "Turn the Dynamic FPS mod off while the bot runs (it slows the game when the window is in the background). Does nothing without that mod.", true);
        integer(perf, "fps-limit", "FPS limit", "Max frame rate while the bot runs (10 to 260). Lower = less work for your computer. 0 = leave your own setting alone.", 60, 0, 260);
    }

    // ── setting helpers: the Meteor setting's name is the file key, its title is shown in the description ──

    private void bool(SettingGroup g, String key, String title, String desc, boolean def) {
        Setting<Boolean> s = g.add(new BoolSetting.Builder().name(key).description(title + ": " + desc).defaultValue(def).build());
        entries.put(key, new Entry<>(s, t -> {
            if (t.equalsIgnoreCase("true")) return true;
            if (t.equalsIgnoreCase("false")) return false;
            return null;
        }, String::valueOf));
    }

    private void string(SettingGroup g, String key, String title, String desc, String def) {
        Setting<String> s = g.add(new StringSetting.Builder().name(key).description(title + ": " + desc).defaultValue(def).build());
        entries.put(key, new Entry<>(s, t -> t, String::trim));
    }

    private void integer(SettingGroup g, String key, String title, String desc, int def, int min, int max) {
        Setting<Integer> s = g.add(new IntSetting.Builder().name(key).description(title + ": " + desc)
            .defaultValue(def).range(min, max).sliderRange(min, max).build());
        entries.put(key, new Entry<>(s, t -> Integer.parseInt(t.trim()), String::valueOf));
    }

    // ── file sync ──

    private void loadFromFile() {
        Properties p = Cfg.readForEditing();
        oldDugSetting = Boolean.parseBoolean(p.getProperty("dug", "false").trim());
        opened.clear();
        for (Map.Entry<String, Entry<?>> e : entries.entrySet()) {
            e.getValue().load(p.getProperty(e.getKey(), ""));
            opened.put(e.getKey(), e.getValue().value());
        }
    }

    private void saveToFile() {
        Map<String, String> changed = new LinkedHashMap<>();
        for (Map.Entry<String, Entry<?>> e : entries.entrySet()) {
            String now = e.getValue().value();
            if (!now.equals(opened.get(e.getKey()))) changed.put(e.getKey(), now);
        }
        if (changed.isEmpty()) return;
        // the highway name now says dug or paved by itself, so the old dug=true line must not add "dug" again
        if (changed.containsKey("highway") && oldDugSetting) changed.put("dug", "false");
        String err = Cfg.writeValues(changed);
        if (err != null) ThmBotAddon.LOG.warn("THM Bot tab: could not save settings ({})", err);
        else ThmBotAddon.LOG.info("THM Bot tab: saved {}", changed.keySet());
        if (err != null) ChatUtils.error("THM Bot: could not save the settings to %s (%s)", Cfg.file().getFileName(), err);
        else {
            ChatUtils.info("THM Bot: saved %d setting(s). They are used the next time the bot starts.", changed.size());
            opened.putAll(changed);
            if (changed.containsKey("dug")) oldDugSetting = false;
        }
    }

    // ── Meteor tab plumbing ──

    @Override
    public TabScreen createScreen(GuiTheme theme) {
        return new ThmBotScreen(theme, this);
    }

    @Override
    public boolean isScreen(Screen screen) {
        return screen instanceof ThmBotScreen;
    }

    private static class ThmBotScreen extends WindowTabScreen {
        private final ThmBotTab tab;

        ThmBotScreen(GuiTheme theme, ThmBotTab tab) {
            super(theme, tab);
            this.tab = tab;
            tab.loadFromFile();
        }

        @Override
        public void initWidgets() {
            add(theme.label("Saved to thm-bot.properties when you close this menu. Used the next time the bot starts.")).expandX();
            add(theme.label("Hover over a setting to see what it does. Rare settings are only in the file.")).expandX();
            add(theme.horizontalSeparator()).expandX();
            add(theme.settings(tab.settings)).expandX();
        }

        @Override
        protected void onClosed() {
            tab.saveToFile();
        }
    }

    /** Draws a star for every character, so the password is not readable on screen (or on stream). */
    public static class MaskedText implements WTextBox.Renderer {
        public MaskedText() {}

        @Override
        public void render(GuiRenderer renderer, double x, double y, String text, Color color) {
            for (int i = 0; i < text.length(); i++) {
                renderer.text("*", x + renderer.theme.textWidth(text, i, false), y, color, false);
            }
        }
    }
}
