package com.thmbot;

import meteordevelopment.meteorclient.MeteorClient;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

/**
 * Settings read from  .minecraft/meteor-client/thm-bot.properties  so the bot can run headless
 * (no GUI to click). A default file is written on first launch. Re-read every time the module starts.
 */
public final class Cfg {
    private Cfg() {}

    // run control
    public static boolean autostart, autostartOnReconnect;
    public static String loginPassword = "";
    public static boolean autoLogin;
    public static String loginCommand = "/login %s";
    public static int authReplyDelayTicks, authMaxTries;
    public static int joinWaitTicks;
    public static boolean quitGameOnFinish;
    public static boolean forceExitOnQuit;
    public static boolean disconnectOnFinish;
    public static boolean dynamicFpsOff;
    public static int fpsLimit;

    // spawn lobby portals
    public static boolean portalsEnabled;
    public static int portalCount, portalStartDelayTicks, portalBetweenDelayTicks, portalSearchRadius,
        portalTimeoutTicks, portalRetries;
    public static double portalTeleportDistance;
    /** Portal positions typed by the user (portal 1, portal 2, ...). Empty = find the nearest portal. */
    public static List<int[]> portalPositions = new ArrayList<>();

    // which highway (null = the line was left empty: use the built-in default)
    public static String highway, dug, obsidian, flipEastWest, sendGoto, kitbot;
    /** How kitbot's goto command is written: "$goto NE" for a paved highway, "$goto dugNE" for a dug one. */
    public static String gotoCommand = "$goto", gotoDugPrefix = "dug";
    /** Switch to the highway in any "$goto ..." to the kitbot that shows up in chat (e.g. typed by hand). */
    public static boolean followGotoInChat = true;

    // chat / tpa
    public static List<String> tpaAllow = new ArrayList<>();
    public static int chatDelayTicks;

    // kitbot teleport after "Going to highway X, please wait to teleport"
    /** tpa, accept, both or off. */
    public static String kitbotTeleport = "tpa";
    public static int kitbotTpaDelayTicks, kitbotTpaRetryTicks, kitbotTpaTries;

    // updates
    public static int updateEveryTicks, updateReplyTicks, updateMaxFails, endTries, endIntervalTicks;
    public static boolean endStopOnSuccess;

    // kit bots
    public static List<String> kitBots = new ArrayList<>();
    public static String kitCommand = "/w %s ?kit elytra 3";
    public static int kitAttempts, kitReplyTicks, kitDropWaitTicks;

    // elytra
    public static int elytraSwapAt, elytraTossAt, elytraWantAtStart, resupplyWornBelow, shulkersPerPull;
    public static boolean mineEnderChestAfter;

    // flight
    public static boolean engineHighwayMode, requireNether;
    public static double maxHeadingError, lookahead;
    public static int headingBadLimit, maxStartLateral, abortLateral, stuckWindowTicks, stuckMinProgress;

    // scanning
    public static int paveFloorY, dugFloorY, scanBehind, scanAhead, endConfirm, landBeforeEnd, noHighwayAfterTicks;
    public static long saveCooldownMs;

    // inventory
    public static int inventoryEveryTicks;
    public static Set<String> keepItems = new HashSet<>();
    public static boolean tossItems, tossBrokenElytras, keepSwords, keepTools, keepArmor, keepHeldItem;

    // THM API / auto-pick
    public static String apiUrl = "https://api.highwaymen.cc";
    public static boolean autoNext, autoObsidian, askApiAtStart;
    public static List<String> autoOrder = new ArrayList<>(), autoModes = new ArrayList<>();
    public static double completeFraction;
    public static long fullLengthCardinal, fullLengthDiagonal;
    public static int apiRetries;
    public static long highwayCooldownMs;

    private static Properties p = new Properties();

    /** Problems found while reading the file (bad numbers, typos...). Filled by load(), shown by Requirements. */
    public static final List<String> problems = new ArrayList<>();
    /** Keys in the user's file that the bot does not know (usually a typo). */
    public static final List<String> unknownKeys = new ArrayList<>();
    /** Settings the user's file did not have, so the default was used (file is from an older version). */
    public static final List<String> missingKeys = new ArrayList<>();

    private static final String DEFAULTS = """
        # THM Highway Bot - read when the module starts. Lines starting with # are comments.

        # ── run control ──
        # Turn the bot on by itself a few seconds after joining a server (needed for headless use).
        autostart=true
        # If the connection drops (kick, server restart, internet hiccup) while the bot is running, turn it back on
        # by itself after the client rejoins. Something still has to do the rejoining: turn on Meteor's
        # "auto-reconnect" module (Misc category). It does NOT restart after the bot stopped on purpose
        # (finished, or a fatal error), or after you switched it off yourself.
        autostart-on-reconnect=true
        # Cracked (offline-mode) login. About a second after joining, the bot types /login with the password
        # below by itself, and again if the server asks. It never registers for you: on a new account, type /register yourself once, then put that
        # same password here. With auto-login=true the password must not be empty.
        auto-login=true
        login-password=
        login-command=/login %s
        auth-reply-delay-ticks=20
        auth-max-tries=3
        # Ticks to wait after joining before logging in / starting (20 ticks = 1 s).
        join-wait-ticks=200
        # When finished or on a fatal error: disconnect, and close the game completely.
        disconnect-on-finish=true
        quit-game-on-finish=true
        # After you press Quit Game, end the process as soon as Minecraft has saved and closed. Without this the
        # game hangs for about 15 seconds after closing (Baritone's background threads keep it running).
        force-exit-on-quit=true

        # ── frame rate ──
        # Turn the Dynamic FPS mod off while the bot runs (it slows the game down when the window is in the
        # background, which is where the bot usually is). It comes back on when the bot stops. Does nothing if
        # you don't have Dynamic FPS.
        dynamic-fps-off=true
        # Max frame rate while the bot runs (10 to 260). Lower = less work for your computer. Below 30 the
        # flying may get less smooth. 0 = don't touch your own Max Framerate setting.
        fps-limit=60

        # ── spawn lobby portals ──
        # After logging in, walk through the nether portals of the spawn lobbies (no Baritone: it faces
        # the nearest portal and walks straight into it, once per portal).
        spawn-portals=true
        portal-count=2
        # Waits (seconds) before the first portal and between portals.
        portal-start-delay-seconds=8
        portal-between-delay-seconds=6
        portal-search-radius=48
        # Give up on a portal after this long standing there, and skip after this many tries.
        portal-timeout-seconds=30
        portal-retries=2
        # A jump in position bigger than this (blocks) in one tick counts as "teleported".
        portal-teleport-distance=20
        # Optional: where the portals are, as  x y z  (F3 screen), one per portal, separated by ;
        # e.g.  portal-positions=12 64 -30; 5 70 18   Leave empty to walk to the nearest portal.
        portal-positions=

        # ── which highway ──
        # When the bot starts, ask the THM API which highway to do: the first unfinished one that nobody is
        # working on (see auto-order below). The highway= line is then only a backup, used if the API cannot
        # be reached. false = always fly the highway= line below.
        ask-api-at-start=true
        # The highway, written the same way as kitbot's $goto: NE = the paved NE highway, dugNE = the dug NE
        # highway. Any of N S E W NE NW SE SW, with "dug" in front for a dug one. "auto" = always ask the
        # THM API (no backup).
        highway=NE
        # Old setting, still read: dug=true turns highway=NE into dugNE. Easier: write highway=dugNE.
        dug=false
        obsidian=true
        # The THM guide's cardinals (East -X) disagree with its diagonals (NE +X). false = vanilla (East +X).
        flip-east-west=false
        # Send "/w kitbot1 $goto <highway>" first. Set false if you are already standing on the highway.
        send-goto=true
        kitbot=kitbot1
        # How the goto command looks. The bot sends  <goto-command> <highway>  e.g. "$goto NE", or for a dug
        # highway "$goto dugNE" (goto-dug-prefix is put in front of the direction). The SAME name also decides
        # how the bot scans the road (paved or dug), so the two can never disagree.
        goto-command=$goto
        goto-dug-prefix=dug
        # If a "$goto <highway>" to the kitbot shows up in chat (for example you typed /w kitbot1 $goto dugSE
        # yourself), the bot switches to that highway and its type, and waits for kitbot's teleport.
        follow-goto-in-chat=true

        # ── chat / tpa ──
        tpa-allow=kitbot1,LegionKits,LegionBackup
        chat-delay-ticks=32

        # ── kitbot teleport ──
        # After "$goto", kitbot whispers "Going to highway dugNW, please wait to teleport". What the bot does then:
        #   tpa    = send /tpa <kitbot> (teleport to the kitbot), and try again if nothing happens
        #   accept = keep typing /tpy <kitbot> to accept kitbot's own teleport request
        #   both   = do both
        #   off    = do nothing extra (a teleport request from kitbot is still accepted when it shows up)
        kitbot-teleport=tpa
        # Seconds to wait after the whisper before the first /tpa (gives kitbot time to get to the highway).
        kitbot-tpa-delay-seconds=5
        # Seconds between tries, and how many tries before sending $goto again.
        kitbot-tpa-retry-seconds=20
        kitbot-tpa-tries=4

        # ── $update timing ──
        update-every-minutes=4
        update-reply-timeout-seconds=40
        update-max-fails=5
        end-tries=6
        end-interval-seconds=60
        end-stop-on-success=true

        # ── elytra resupply ──
        kit-bots=LegionKits
        kit-command=/w %s ?kit elytra 3
        kit-attempts=3
        kit-reply-timeout-seconds=60
        kit-drop-wait-seconds=20
        elytra-swap-at=5
        elytra-toss-at=1
        elytra-want-at-start=3
        resupply-worn-below=60
        shulkers-per-pull=2
        mine-ender-chest-after=true

        # ── flight ──
        # highway-mode = VolytraFly Autohighway   |   autopilot-steer = VolytraFly autopilot, bot steers
        engine=highway-mode
        require-nether=true
        max-heading-error-degrees=25
        heading-bad-limit=6
        lookahead=40
        max-start-lateral=20
        abort-lateral=40
        stuck-window-seconds=10
        stuck-min-progress=20

        # ── highway geometry / scanning ──
        pave-floor-y=120
        dug-floor-y=119
        scan-behind=16
        scan-ahead=96
        end-confirm-cells=32
        land-before-end=6
        no-highway-after-seconds=20
        save-cooldown-minutes=10

        # ── THM API / auto-pick (https://github.com/Magnus-Krill/THM-Public-API) ──
        api-url=https://api.highwaymen.cc
        # After finishing a highway, go on to the next incomplete one with no workers (needs the API).
        # Also applies when highway=auto. false = stop after one highway.
        auto-next=true
        # Order to try. Modes: pave = paved highway, dug = dug highway. All modes are tried per direction list in order.
        auto-modes=pave,dug
        auto-order=N,NE,E,SE,S,SW,W,NW
        # Plain paving (no obsidian)? Most paved highways have 3 obsidian in the middle.
        auto-obsidian=true
        # A highway counts as complete at this fraction of its full length. Pave uses the paved length,
        # dug uses the mapped length (paved + dug). Full lengths are GUESSES (world border 30,000,000):
        # check the "pick:" log lines against the real numbers and adjust.
        complete-fraction=0.999
        full-length-cardinal=29999984
        full-length-diagonal=42426360
        # Tries (30 s apart) before giving up when the API is unreachable.
        api-retries=3
        # After a highway has been updated (finished by this bot, or someone else was seen working on it in the
        # THM API), do not pick it again for this many minutes. Remembered in thm-bot/highway-cooldowns.properties
        # so it survives restarts. 0 = off.
        highway-cooldown-minutes=60

        # ── inventory whitelist (registry names; shulker boxes and pickaxes are always kept) ──
        inventory-every-seconds=5
        # Throw away items that are not kept (false = never throw anything away, except broken elytras below).
        toss-items=true
        # Throw away elytras that are about to break.
        toss-broken-elytras=true
        # Always keep these, whatever keep-items says:
        # swords (and maces), axes/shovels/shears, armor, and whatever is in your hand.
        keep-swords=true
        keep-tools=true
        keep-armor=true
        keep-held-item=true
        # More items to keep, by name. Start a name with * to match the end: *_sword keeps every sword.
        keep-items=elytra,firework_rocket,ender_chest,obsidian,netherrack,blackstone,basalt,golden_apple,enchanted_golden_apple,totem_of_undying,ender_pearl,cooked_beef,experience_bottle
        """;

    public static Path file() {
        return MeteorClient.FOLDER.toPath().resolve("thm-bot.properties");
    }

    /** Settings older versions wrote that are no longer used: ignored quietly instead of called a typo. */
    private static final java.util.Set<String> RETIRED_KEYS = java.util.Set.of("register-command");

    public static void load() {
        problems.clear();
        unknownKeys.clear();
        missingKeys.clear();
        Path f = file();
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, DEFAULTS);
            }
            p = new Properties();
            try (InputStream in = Files.newInputStream(f)) { p.load(in); }
        } catch (IOException | IllegalArgumentException e) {
            p = new Properties();
            problems.add("could not read " + f + " (" + e.getMessage() + ") - using the default settings");
        }
        Properties d = new Properties();
        try { d.load(new java.io.StringReader(DEFAULTS)); } catch (IOException ignored) {}
        for (String k : p.stringPropertyNames()) if (!d.containsKey(k) && !RETIRED_KEYS.contains(k)) unknownKeys.add(k);
        for (String k : d.stringPropertyNames()) if (!p.containsKey(k)) { missingKeys.add(k); p.setProperty(k, d.getProperty(k)); }

        autostart = bool("autostart");
        autostartOnReconnect = bool("autostart-on-reconnect");
        autoLogin = bool("auto-login");
        loginPassword = str("login-password");
        loginCommand = str("login-command");
        authReplyDelayTicks = integer("auth-reply-delay-ticks");
        authMaxTries = Math.max(1, integer("auth-max-tries"));
        joinWaitTicks = integer("join-wait-ticks");
        disconnectOnFinish = bool("disconnect-on-finish");
        quitGameOnFinish = bool("quit-game-on-finish");
        forceExitOnQuit = bool("force-exit-on-quit");
        dynamicFpsOff = bool("dynamic-fps-off");
        fpsLimit = integer("fps-limit");

        portalsEnabled = bool("spawn-portals");
        portalCount = integer("portal-count");
        portalStartDelayTicks = integer("portal-start-delay-seconds") * 20;
        portalBetweenDelayTicks = integer("portal-between-delay-seconds") * 20;
        portalSearchRadius = Math.max(4, integer("portal-search-radius"));
        portalTimeoutTicks = integer("portal-timeout-seconds") * 20;
        portalRetries = Math.max(1, integer("portal-retries"));
        portalTeleportDistance = dbl("portal-teleport-distance");
        portalPositions = new ArrayList<>();
        for (String part : str("portal-positions").split(";")) {
            String t = part.trim().replace(",", " ");
            if (t.isEmpty()) continue;
            String[] n = t.split("\\s+");
            try {
                if (n.length != 3) throw new NumberFormatException();
                portalPositions.add(new int[] { Integer.parseInt(n[0]), Integer.parseInt(n[1]), Integer.parseInt(n[2]) });
            } catch (NumberFormatException e) {
                problems.add("portal-positions: \"" + part.trim() + "\" should be three whole numbers  x y z  (ignored)");
            }
        }

        highway = optional("highway");
        dug = optional("dug");
        obsidian = optional("obsidian");
        flipEastWest = optional("flip-east-west");
        sendGoto = optional("send-goto");
        kitbot = optional("kitbot");
        gotoCommand = str("goto-command").isEmpty() ? "$goto" : str("goto-command");
        gotoDugPrefix = str("goto-dug-prefix").isEmpty() ? "dug" : str("goto-dug-prefix");
        followGotoInChat = bool("follow-goto-in-chat");

        tpaAllow = list("tpa-allow");
        chatDelayTicks = integer("chat-delay-ticks");

        kitbotTeleport = str("kitbot-teleport").toLowerCase(Locale.ROOT);
        if (!List.of("tpa", "accept", "both", "off").contains(kitbotTeleport)) {
            problems.add("kitbot-teleport=" + str("kitbot-teleport") + " should be tpa, accept, both or off (using tpa)");
            kitbotTeleport = "tpa";
        }
        kitbotTpaDelayTicks = Math.max(0, integer("kitbot-tpa-delay-seconds")) * 20;
        kitbotTpaRetryTicks = Math.max(5, integer("kitbot-tpa-retry-seconds")) * 20;
        kitbotTpaTries = Math.max(1, integer("kitbot-tpa-tries"));

        updateEveryTicks = integer("update-every-minutes") * 20 * 60;
        updateReplyTicks = integer("update-reply-timeout-seconds") * 20;
        updateMaxFails = integer("update-max-fails");
        endTries = integer("end-tries");
        endIntervalTicks = integer("end-interval-seconds") * 20;
        endStopOnSuccess = bool("end-stop-on-success");

        kitBots = list("kit-bots");
        kitCommand = str("kit-command");
        kitAttempts = integer("kit-attempts");
        kitReplyTicks = integer("kit-reply-timeout-seconds") * 20;
        kitDropWaitTicks = integer("kit-drop-wait-seconds") * 20;

        elytraSwapAt = integer("elytra-swap-at");
        elytraTossAt = integer("elytra-toss-at");
        elytraWantAtStart = integer("elytra-want-at-start");
        resupplyWornBelow = integer("resupply-worn-below");
        shulkersPerPull = integer("shulkers-per-pull");
        mineEnderChestAfter = bool("mine-ender-chest-after");

        engineHighwayMode = !str("engine").equalsIgnoreCase("autopilot-steer");
        if (!str("engine").equalsIgnoreCase("autopilot-steer") && !str("engine").equalsIgnoreCase("highway-mode"))
            problems.add("engine=" + str("engine") + " should be highway-mode or autopilot-steer");
        requireNether = bool("require-nether");
        maxHeadingError = dbl("max-heading-error-degrees");
        headingBadLimit = integer("heading-bad-limit");
        lookahead = dbl("lookahead");
        maxStartLateral = integer("max-start-lateral");
        abortLateral = integer("abort-lateral");
        stuckWindowTicks = integer("stuck-window-seconds") * 20;
        stuckMinProgress = integer("stuck-min-progress");

        paveFloorY = integer("pave-floor-y");
        dugFloorY = integer("dug-floor-y");
        scanBehind = integer("scan-behind");
        scanAhead = integer("scan-ahead");
        endConfirm = integer("end-confirm-cells");
        landBeforeEnd = integer("land-before-end");
        noHighwayAfterTicks = integer("no-highway-after-seconds") * 20;
        saveCooldownMs = integer("save-cooldown-minutes") * 60_000L;

        inventoryEveryTicks = integer("inventory-every-seconds") * 20;
        keepItems = new HashSet<>();
        for (String k : list("keep-items")) keepItems.add(k.toLowerCase(Locale.ROOT).replace("minecraft:", ""));
        tossItems = bool("toss-items");
        tossBrokenElytras = bool("toss-broken-elytras");
        keepSwords = bool("keep-swords");
        keepTools = bool("keep-tools");
        keepArmor = bool("keep-armor");
        keepHeldItem = bool("keep-held-item");

        apiUrl = str("api-url").replaceAll("/+$", "");
        autoNext = bool("auto-next");
        askApiAtStart = bool("ask-api-at-start");
        autoModes = list("auto-modes");
        autoOrder = list("auto-order");
        autoObsidian = bool("auto-obsidian");
        completeFraction = dbl("complete-fraction");
        fullLengthCardinal = (long) dbl("full-length-cardinal");
        fullLengthDiagonal = (long) dbl("full-length-diagonal");
        apiRetries = Math.max(1, integer("api-retries"));
        highwayCooldownMs = Math.max(0, integer("highway-cooldown-minutes")) * 60_000L;
    }

    /**
     * The file's values with the defaults filled in for anything it does not have, without changing the
     * bot's current settings. Used by the in-game "THM Bot" tab. Creates the file if it is not there yet.
     */
    public static Properties readForEditing() {
        Properties out = new Properties();
        try { out.load(new java.io.StringReader(DEFAULTS)); } catch (IOException ignored) {}
        Path f = file();
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, DEFAULTS);
            }
            Properties fromFile = new Properties();
            try (InputStream in = Files.newInputStream(f)) { fromFile.load(in); }
            for (String k : fromFile.stringPropertyNames()) out.setProperty(k, fromFile.getProperty(k).trim());
        } catch (IOException | IllegalArgumentException e) {
            ThmBotAddon.LOG.warn("THM Bot tab: could not read {} ({})", f, e.getMessage());
        }
        return out;
    }

    /**
     * Writes these key=value pairs into the properties file. A line that is already there is changed in place
     * (so the comments and the order stay as they are), a missing one is added at the end.
     * @return null when it worked, otherwise what went wrong
     */
    public static String writeValues(Map<String, String> values) {
        if (values.isEmpty()) return null;
        Path f = file();
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, DEFAULTS);
            }
            String text = Files.readString(f);
            StringBuilder added = new StringBuilder();
            for (Map.Entry<String, String> e : values.entrySet()) {
                // backslashes are special in .properties files, so they are written doubled
                String line = e.getKey() + "=" + e.getValue().replace("\\", "\\\\");
                java.util.regex.Matcher m = java.util.regex.Pattern
                    .compile("(?m)^[ \\t]*" + java.util.regex.Pattern.quote(e.getKey()) + "[ \\t]*[=:].*$").matcher(text);
                if (m.find()) text = text.substring(0, m.start()) + line + text.substring(m.end());
                else added.append(line).append("\n");
            }
            if (!added.isEmpty()) {
                if (!text.endsWith("\n")) text += "\n";
                text += added;
            }
            Files.writeString(f, text);
            return null;
        } catch (IOException e) {
            return e.getMessage();
        }
    }

    /**
     * The highway typed in highway= ("NE", "dugNE"...), or null when it is not a highway (or "auto").
     * The old dug=true line still counts: it makes a plain "NE" into dugNE.
     */
    public static Highway.Choice manualHighway() {
        Highway.Choice c = Highway.parse(highway != null ? highway : "NE");
        if (c == null) return null;
        if (!c.dug() && dug != null && Boolean.parseBoolean(dug)) c = new Highway.Choice(c.dir(), true);
        return c;
    }

    public static boolean isAuto() {
        return highway != null && highway.equalsIgnoreCase("auto");
    }

    /** Does the bot ask the THM API for its first highway (instead of taking highway= as it is)? */
    public static boolean pickAtStart() {
        return isAuto() || (askApiAtStart && !apiUrl.isEmpty());
    }

    private static String str(String k) { return p.getProperty(k, "").trim(); }
    private static String optional(String k) { String v = str(k); return v.isEmpty() ? null : v; }
    private static boolean bool(String k) {
        String v = str(k);
        if (!v.equalsIgnoreCase("true") && !v.equalsIgnoreCase("false"))
            problems.add(k + "=" + v + " should be true or false (using false)");
        return Boolean.parseBoolean(v);
    }
    private static int integer(String k) {
        try { return Integer.parseInt(str(k)); } catch (NumberFormatException e) {
            problems.add(k + "=" + str(k) + " is not a whole number (using 0)");
            return 0;
        }
    }
    private static double dbl(String k) {
        try { return Double.parseDouble(str(k)); } catch (NumberFormatException e) {
            problems.add(k + "=" + str(k) + " is not a number (using 0)");
            return 0;
        }
    }
    private static List<String> list(String k) {
        List<String> out = new ArrayList<>();
        for (String s : str(k).split(",")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }
}
