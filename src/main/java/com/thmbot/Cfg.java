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
    public static boolean autostart;
    public static String loginPassword = "";
    public static int joinWaitTicks;
    public static boolean quitGameOnFinish;
    public static boolean disconnectOnFinish;

    // module-setting overrides (null = use the module's GUI setting)
    public static String highway, dug, obsidian, flipEastWest, sendGoto, kitbot;

    // chat / tpa
    public static List<String> tpaAllow = new ArrayList<>();
    public static int chatDelayTicks;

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

    // THM API / auto-pick
    public static String apiUrl = "https://api.highwaymen.cc";
    public static boolean autoNext, autoObsidian;
    public static List<String> autoOrder = new ArrayList<>(), autoModes = new ArrayList<>();
    public static double completeFraction;
    public static long fullLengthCardinal, fullLengthDiagonal;
    public static int apiRetries;

    private static Properties p = new Properties();

    private static final String DEFAULTS = """
        # THM Highway Bot - read when the module starts. Lines starting with # are comments.

        # ── run control ──
        # Turn the bot on by itself a few seconds after joining a server (needed for headless use).
        autostart=true
        # Sent as "/login <password>" after joining. Leave empty if not needed.
        login-password=
        # Ticks to wait after joining before logging in / starting (20 ticks = 1 s).
        join-wait-ticks=200
        # When finished or on a fatal error: disconnect, and close the game completely.
        disconnect-on-finish=true
        quit-game-on-finish=true

        # ── which highway ── (leave a key out to use the module's GUI setting)
        # N S E W NE NW SE SW, or "auto" = ask the THM API for an incomplete highway with no workers on it
        highway=NE
        dug=false
        obsidian=true
        # The THM guide's cardinals (East -X) disagree with its diagonals (NE +X). false = vanilla (East +X).
        flip-east-west=false
        # Send "/w kitbot1 $goto <highway>" first. Set false if you are already standing on the highway.
        send-goto=true
        kitbot=kitbot1

        # ── chat / tpa ──
        tpa-allow=kitbot1,LegionKits,LegionBackup
        chat-delay-ticks=32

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

        # ── inventory whitelist (registry names; shulker boxes and pickaxes are always kept) ──
        inventory-every-seconds=5
        keep-items=elytra,firework_rocket,ender_chest,obsidian,netherrack,blackstone,basalt,golden_apple,enchanted_golden_apple,totem_of_undying,ender_pearl,cooked_beef,experience_bottle
        """;

    public static Path file() {
        return MeteorClient.FOLDER.toPath().resolve("thm-bot.properties");
    }

    public static void load() {
        Path f = file();
        try {
            if (!Files.exists(f)) {
                Files.createDirectories(f.getParent());
                Files.writeString(f, DEFAULTS);
            }
            p = new Properties();
            try (InputStream in = Files.newInputStream(f)) { p.load(in); }
        } catch (IOException e) {
            p = new Properties();
        }
        Properties d = new Properties();
        try { d.load(new java.io.StringReader(DEFAULTS)); } catch (IOException ignored) {}
        for (String k : d.stringPropertyNames()) if (!p.containsKey(k)) p.setProperty(k, d.getProperty(k));

        autostart = bool("autostart");
        loginPassword = str("login-password");
        joinWaitTicks = integer("join-wait-ticks");
        disconnectOnFinish = bool("disconnect-on-finish");
        quitGameOnFinish = bool("quit-game-on-finish");

        highway = optional("highway");
        dug = optional("dug");
        obsidian = optional("obsidian");
        flipEastWest = optional("flip-east-west");
        sendGoto = optional("send-goto");
        kitbot = optional("kitbot");

        tpaAllow = list("tpa-allow");
        chatDelayTicks = integer("chat-delay-ticks");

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
        keepItems = new HashSet<>(list("keep-items"));

        apiUrl = str("api-url").replaceAll("/+$", "");
        autoNext = bool("auto-next");
        autoModes = list("auto-modes");
        autoOrder = list("auto-order");
        autoObsidian = bool("auto-obsidian");
        completeFraction = dbl("complete-fraction");
        fullLengthCardinal = (long) dbl("full-length-cardinal");
        fullLengthDiagonal = (long) dbl("full-length-diagonal");
        apiRetries = Math.max(1, integer("api-retries"));
    }

    public static boolean isAuto() {
        return highway != null && highway.equalsIgnoreCase("auto");
    }

    private static String str(String k) { return p.getProperty(k, "").trim(); }
    private static String optional(String k) { String v = str(k); return v.isEmpty() ? null : v; }
    private static boolean bool(String k) { return Boolean.parseBoolean(str(k)); }
    private static int integer(String k) {
        try { return Integer.parseInt(str(k)); } catch (NumberFormatException e) { return 0; }
    }
    private static double dbl(String k) {
        try { return Double.parseDouble(str(k)); } catch (NumberFormatException e) { return 0; }
    }
    private static List<String> list(String k) {
        List<String> out = new ArrayList<>();
        for (String s : str(k).split(",")) if (!s.isBlank()) out.add(s.trim());
        return out;
    }
}
