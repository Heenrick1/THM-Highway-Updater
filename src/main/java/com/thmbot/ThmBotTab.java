package com.thmbot;

import meteordevelopment.meteorclient.gui.GuiTheme;
import meteordevelopment.meteorclient.gui.renderer.GuiRenderer;
import meteordevelopment.meteorclient.gui.tabs.Tab;
import meteordevelopment.meteorclient.gui.tabs.TabScreen;
import meteordevelopment.meteorclient.gui.tabs.WindowTabScreen;
import meteordevelopment.meteorclient.gui.widgets.input.WTextBox;
import meteordevelopment.meteorclient.settings.BoolSetting;
import meteordevelopment.meteorclient.settings.DoubleSetting;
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
        integer(run, "join-wait-ticks", "Wait after joining (ticks)", "How long to wait after joining before starting. 20 ticks = 1 second.", 200, 0, 2400);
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
        integer(login, "auth-max-tries", "Login tries", "How many times to type /login before giving up.", 3, 1, 10);
        integer(login, "auth-reply-delay-ticks", "Wait before /login (ticks)", "Ticks to wait before typing /login after the server asks. 20 ticks = 1 second.", 20, 0, 200);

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
        string(hw, "auto-order", "Highway order", "Order to try highways in when asking THM, separated by commas.", "N,NE,E,SE,S,SW,W,NW");
        string(hw, "auto-modes", "Highway types", "Which types to do when asking THM: pave, dug, or both (pave,dug).", "pave,dug");
        bool(hw, "auto-obsidian", "THM highways have obsidian", "Paved highways picked from THM have 3 obsidian in the middle.", true);
        integer(hw, "highway-cooldown-minutes", "Wait before same highway again",
            "Minutes to stay away from a highway after it was updated (by this bot, or someone else THM shows working on it). 0 = off.", 60, 0, 1440);
        decimal(hw, "complete-fraction", "Counts as finished at", "A highway counts as complete at this part of its full length (0.999 = 99.9 %).", 0.999, 0.5, 1, 3);
        integer(hw, "api-retries", "THM website tries", "Tries (30 s apart) before giving up when the THM website cannot be reached.", 3, 1, 20);
        bool(hw, "flip-east-west", "Flip east and west", "Treat East as -X and West as +X (how the THM guide words the straight highways). Off = normal Minecraft directions.", false);

        SettingGroup kit = settings.createGroup("Kitbot and teleports");
        bool(kit, "send-goto", "Ask kitbot to take me there", "Start by sending \"/w <kitbot> $goto <highway>\". Turn off if you already stand on the highway.", true);
        string(kit, "kitbot", "Kitbot name", "Name of the bot that answers $goto and $update.", "kitbot1");
        bool(kit, "follow-goto-in-chat", "Follow $goto from chat",
            "If you send kitbot a $goto yourself (e.g. /w kitbot1 $goto dugSE), the bot switches to that highway and its type (dug or paved) and waits for the teleport.", true);
        Setting<KitbotTp> kitTp = kit.add(new EnumSetting.Builder<KitbotTp>()
            .name("kitbot-teleport")
            .description("What to do when kitbot whispers \"Going to highway ..., please wait to teleport\". tpa = send /tpa to kitbot (teleport to it). accept = keep typing /tpy to accept kitbot's request. both = do both. off = only accept a request when one shows up.")
            .defaultValue(KitbotTp.tpa)
            .build());
        entries.put("kitbot-teleport", new Entry<>(kitTp, t -> KitbotTp.valueOf(t.trim().toLowerCase(java.util.Locale.ROOT)), KitbotTp::name));
        integer(kit, "kitbot-tpa-delay-seconds", "Wait before teleporting", "Seconds to wait after kitbot's whisper before the first /tpa.", 5, 0, 120);
        integer(kit, "kitbot-tpa-retry-seconds", "Time between teleport tries", "Seconds between /tpa tries if nothing happens.", 20, 5, 300);
        integer(kit, "kitbot-tpa-tries", "Teleport tries", "How many /tpa tries before sending $goto again.", 4, 1, 20);
        string(kit, "tpa-allow", "Accept teleports from", "Players whose /tpa requests the bot accepts, separated by commas.", "kitbot1,LegionKits,LegionBackup");
        integer(kit, "chat-delay-ticks", "Time between chat messages (ticks)", "Ticks between the bot's own chat messages, so the server does not kick for spam. 20 ticks = 1 second.", 32, 0, 200);

        SettingGroup upd = settings.createGroup("Progress updates ($update)");
        integer(upd, "update-every-minutes", "Update every (minutes)", "Send \"$update <highway>\" to kitbot this often while flying.", 4, 1, 60);
        integer(upd, "update-reply-timeout-seconds", "Wait for kitbot (seconds)", "How long to wait for kitbot's teleport after an $update.", 40, 5, 300);
        integer(upd, "update-max-fails", "Disconnect after fails", "Disconnect after this many $updates in a row got no answer.", 5, 1, 50);
        integer(upd, "end-tries", "Updates at the end", "How many times to send $update at the end of a highway.", 6, 1, 50);
        integer(upd, "end-interval-seconds", "Time between end updates (seconds)", "Seconds between the $updates at the end of a highway.", 60, 5, 600);
        bool(upd, "end-stop-on-success", "Stop when an end update works", "Stop sending end-of-highway $updates once kitbot answered one.", true);

        SettingGroup ely = settings.createGroup("Elytras");
        string(ely, "kit-bots", "Elytra kit bots", "Bots to ask for new elytras, separated by commas.", "LegionKits");
        string(ely, "kit-command", "Kit command", "What to send to a kit bot. %s is replaced by the kit bot's name.", "/w %s ?kit elytra 3");
        integer(ely, "kit-attempts", "Kit tries per bot", "How many times to ask each kit bot.", 3, 1, 10);
        integer(ely, "kit-reply-timeout-seconds", "Wait for kit (seconds)", "How long to wait for a kit bot's teleport.", 60, 5, 600);
        integer(ely, "kit-drop-wait-seconds", "Wait for kit drop (seconds)", "How long to wait for the kit to be dropped after the teleport.", 20, 1, 300);
        integer(ely, "elytra-want-at-start", "Elytras needed to start", "Restock before taking off if you have fewer good elytras than this.", 3, 1, 36);
        integer(ely, "elytra-swap-at", "Swap elytra at (uses left)", "Put on a fresh elytra when the worn one has this many uses left.", 5, 1, 400);
        integer(ely, "elytra-toss-at", "Broken at (uses left)", "An elytra with this many uses left (or fewer) counts as broken.", 1, 0, 400);
        integer(ely, "resupply-worn-below", "Count as worn below", "Elytras with fewer uses left than this do not count as good when restocking.", 60, 0, 432);
        integer(ely, "shulkers-per-pull", "Shulkers per ender chest trip", "How many elytra shulkers to take out of the ender chest at once.", 2, 1, 27);
        bool(ely, "mine-ender-chest-after", "Pick up ender chest after", "Mine the placed ender chest again after using it.", true);

        SettingGroup inv = settings.createGroup("Inventory (what to throw away)");
        bool(inv, "toss-items", "Throw away junk", "Every few seconds, throw away items that are not on the keep list. Off = never throw anything away (except broken elytras, below).", true);
        bool(inv, "toss-broken-elytras", "Throw away broken elytras", "Throw away elytras that are about to break.", true);
        bool(inv, "keep-swords", "Keep swords", "Never throw away a sword (or mace).", true);
        bool(inv, "keep-tools", "Keep tools", "Never throw away axes, shovels or shears. Pickaxes and shulker boxes are always kept.", true);
        bool(inv, "keep-armor", "Keep armor", "Never throw away helmets, chestplates, leggings or boots.", true);
        bool(inv, "keep-held-item", "Keep what I hold", "Never throw away the item in your hand.", true);
        string(inv, "keep-items", "Other items to keep", "Item names to keep, separated by commas. Start a name with * to match the end: *_sword keeps every sword.",
            "elytra,firework_rocket,ender_chest,obsidian,netherrack,blackstone,basalt,golden_apple,enchanted_golden_apple,totem_of_undying,ender_pearl,cooked_beef,experience_bottle");
        integer(inv, "inventory-every-seconds", "Check inventory every (seconds)", "How often to look for things to throw away. 0 = never.", 5, 0, 300);

        SettingGroup fly = settings.createGroup("Flying");
        Setting<Engine> engine = fly.add(new EnumSetting.Builder<Engine>()
            .name("engine")
            .description("highway-mode = VolytraFly's Autohighway flies. autopilot-steer = VolytraFly's autopilot, and the bot steers.")
            .defaultValue(Engine.HIGHWAY_MODE)
            .build());
        entries.put("engine", new Entry<>(engine, Engine::of, Engine::fileName));
        bool(fly, "require-nether", "Only fly in the Nether", "Refuse to start when not in the Nether.", true);
        decimal(fly, "max-heading-error-degrees", "Max wrong direction (degrees)", "How far off the highway's direction counts as flying the wrong way.", 25, 1, 90, 0);
        integer(fly, "heading-bad-limit", "Wrong direction checks", "Land after this many checks in a row in the wrong direction.", 6, 1, 100);
        decimal(fly, "lookahead", "Look ahead (blocks)", "How far ahead the bot aims when it steers.", 40, 5, 200, 0);
        integer(fly, "max-start-lateral", "Max distance from highway at start", "Blocks you may stand to the side of the highway when taking off.", 20, 1, 200);
        integer(fly, "abort-lateral", "Max distance from highway in flight", "Land if you drift this many blocks to the side.", 40, 1, 500);
        integer(fly, "stuck-window-seconds", "Stuck check (seconds)", "How long to measure progress for the stuck check.", 10, 1, 120);
        integer(fly, "stuck-min-progress", "Stuck below (blocks)", "Count as stuck if you moved less than this along the highway in that time.", 20, 1, 1000);

        SettingGroup scan = settings.createGroup("Scanning the highway");
        integer(scan, "pave-floor-y", "Paved floor height (Y)", "The Y level of a paved highway's floor.", 120, -64, 320);
        integer(scan, "dug-floor-y", "Dug floor height (Y)", "The Y level of a dug highway's floor.", 119, -64, 320);
        integer(scan, "scan-behind", "Scan behind (blocks)", "How far behind you to check the highway.", 16, 0, 256);
        integer(scan, "scan-ahead", "Scan ahead (blocks)", "How far ahead of you to check the highway.", 96, 8, 512);
        integer(scan, "end-confirm-cells", "End check (blocks)", "How many missing blocks in a row mean the highway has ended.", 32, 4, 512);
        integer(scan, "land-before-end", "Land before end (blocks)", "Land this many blocks before the end.", 6, 0, 100);
        integer(scan, "no-highway-after-seconds", "No highway after (seconds)", "Stop if no highway is seen for this long.", 20, 1, 600);
        integer(scan, "save-cooldown-minutes", "Save problem chunks every (minutes)", "Wait at least this long between two saves of the chunks around a problem.", 10, 0, 600);

        SettingGroup lobby = settings.createGroup("Spawn lobby");
        bool(lobby, "spawn-portals", "Walk through portals", "After logging in, walk through the nether portals of the spawn lobbies.", true);
        integer(lobby, "portal-count", "Number of portals", "How many lobby portals to walk through.", 2, 0, 10);
        integer(lobby, "portal-start-delay-seconds", "Wait before first portal",
            "Seconds to wait (after the 15 s join wait) before walking to the first portal.", 8, 0, 120);
        integer(lobby, "portal-between-delay-seconds", "Wait between portals", "Seconds to wait between portals.", 6, 0, 120);
        integer(lobby, "portal-timeout-seconds", "Give up on a portal after", "Seconds to try one portal before trying again.", 30, 5, 300);
        integer(lobby, "portal-retries", "Portal tries", "Tries per portal before skipping it.", 2, 1, 10);
        integer(lobby, "portal-search-radius", "Portal search radius", "How far (blocks) to look for the nearest portal.", 48, 4, 128);
        string(lobby, "portal-positions", "Portal positions",
            "Optional. Where each portal is, as x y z from the F3 screen, separated by ; (e.g. 12 64 -30; 5 70 18). Empty = walk to the nearest portal.", "");

        SettingGroup perf = settings.createGroup("Performance");
        bool(perf, "dynamic-fps-off", "Turn off Dynamic FPS", "Turn the Dynamic FPS mod off while the bot runs (it slows the game when the window is in the background). Does nothing without that mod.", true);
        integer(perf, "fps-limit", "FPS limit", "Max frame rate while the bot runs (10 to 260). Lower = less work for your computer. 0 = leave your own setting alone.", 60, 0, 260);
    }

    /** kitbot-teleport choices; the names are the file values. */
    public enum KitbotTp { tpa, accept, both, off }

    /** engine= choices. */
    public enum Engine {
        HIGHWAY_MODE, AUTOPILOT_STEER;

        public String fileName() { return name().toLowerCase(java.util.Locale.ROOT).replace('_', '-'); }

        @Override public String toString() { return fileName(); }

        static Engine of(String text) {
            return text.trim().equalsIgnoreCase("autopilot-steer") ? AUTOPILOT_STEER : HIGHWAY_MODE;
        }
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

    private void decimal(SettingGroup g, String key, String title, String desc, double def, double min, double max, int places) {
        Setting<Double> s = g.add(new DoubleSetting.Builder().name(key).description(title + ": " + desc)
            .defaultValue(def).range(min, max).sliderRange(min, max).decimalPlaces(places).build());
        entries.put(key, new Entry<>(s, t -> Double.parseDouble(t.trim()),
            v -> places == 0 ? String.valueOf(Math.round(v)) : String.valueOf(v)));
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
            add(theme.label("Hover over a setting to see what it does. Click a group name to open or close it.")).expandX();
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
