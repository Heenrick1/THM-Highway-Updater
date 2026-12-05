package com.thmbot;

import meteordevelopment.meteorclient.events.game.ReceiveMessageEvent;
import meteordevelopment.meteorclient.events.world.TickEvent;
import meteordevelopment.meteorclient.settings.Setting;
import meteordevelopment.meteorclient.systems.modules.Categories;
import meteordevelopment.meteorclient.systems.modules.Module;
import meteordevelopment.meteorclient.systems.modules.Modules;
import meteordevelopment.meteorclient.utils.player.ChatUtils;
import meteordevelopment.meteorclient.utils.player.InvUtils;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import meteordevelopment.meteorclient.utils.world.Dimension;
import meteordevelopment.orbit.EventHandler;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Flies a highway with VolytraFly and looks after everything around the flight:
 *
 *   /w kitbot1 $goto <hw>  ->  /tpy  ->  checks  ->  (elytra top-up)  ->  takeoff  ->  FLYING
 *   FLYING: heading / lateral / progress checks, problem scan + 3x3 chunk saves, elytra upkeep,
 *           "/w kitbot1 $update <hw>" every 4 min (5 misses in a row = land + disconnect)
 *   end of highway -> land -> "$update" every 1 min, up to 6 times -> disconnect
 *
 * VolytraFly is controlled purely through its settings, looked up by name, so this addon does not
 * need to be compiled against it.
 */
public class HighwayBot extends Module {
    private enum State { PICKING, PREP_WAIT, GOTO_WAIT_TPA, GOTO_WAIT_TP, PREP, RESUPPLY, TAKEOFF, FLYING, LANDING, END_UPDATES, DONE }
    private enum LandReason { END, RESUPPLY, FATAL }

    private static final Pattern[] TPA_PATTERNS = {
        Pattern.compile("(\\w{3,16}) (?:has )?(?:requested|wants|would like) to teleport to you", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(\\w{3,16}) (?:has )?(?:requested|wants|would like) you to teleport to (?:them|him|her)", Pattern.CASE_INSENSITIVE),
        Pattern.compile("(?:teleport request from|tpa from|tpahere from) (\\w{3,16})", Pattern.CASE_INSENSITIVE),
    };

    /**
     * kitbot's answer to $goto: "KitBot1 whispers: Going to highway dugNW, please wait to teleport".
     * Exact and narrow on purpose: only this whisper starts the teleport to the kitbot.
     */
    private static final Pattern KITBOT_GOING = Pattern.compile(
        "^\\s*(\\w{2,16}) whispers(?: to you)?:\\s*going to highway\\s+(\\w{1,8})\\s*,?\\s*please wait to teleport",
        Pattern.CASE_INSENSITIVE);

    // run state
    private State state = State.DONE;
    private Highway hw;
    private HighwayScanner scanner;
    private ElytraSupply supply;
    private String kitbot;
    private int tick;
    private int unmatchedLogAt;
    private int waitUntil;
    private String fatalReason;

    // chat + tpa
    private final Deque<String> chatQueue = new ArrayDeque<>();
    private int chatCooldown;
    private final Set<String> tpaWait = new HashSet<>();
    private boolean tpaGot;

    // goto
    private int gotoTries, gotoDeadline;
    private boolean gotoWaiting;
    private Vec3 gotoStart;
    private boolean supplyTried;
    /** The kitbot that whispered "please wait to teleport" (null = none yet), and the /tpa retry state. */
    private String kitTpName;
    private int kitTpNextAt, kitTpTries;
    private Vec3 kitTpFrom;

    // takeoff / flight
    private boolean vfConfigured;
    private int takeoffTicks, relaunches, notFlying, flightStart;
    private int headingBad, stuckTick;
    private double stuckProg;
    private int lastUpdateTick, updateDeadline, updateFails;
    private boolean updating;

    // THM API auto-pick
    private boolean flip;
    private final Set<String> visited = new HashSet<>();
    private CompletableFuture<ThmApi.Snapshot> pickFuture;
    private int pickTries, pickRetryAt;
    /** The highway= from the settings, flown if the API cannot be reached for the very first pick. */
    private Highway startFallback;
    private boolean startFallbackGoto;

    // landing / end
    private LandReason landReason;
    private int landTicks, grounded;
    private int endTry, endNextAt, endDeadline;
    private boolean endWaiting;

    public HighwayBot() {
        super(Categories.Movement, "thm-highway-bot", "Flies a highway with VolytraFly, scans it, talks to kitbot1 and restocks elytras. Its settings are in the \"THM Bot\" tab at the top of this menu.");
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Lifecycle
    // ═════════════════════════════════════════════════════════════════════════
    @Override
    public void onActivate() {
        if (mc.player == null || mc.level == null) { warning("Join a world first."); toggle(); return; }
        Cfg.load();
        flip = Cfg.flipEastWest != null ? Boolean.parseBoolean(Cfg.flipEastWest) : false;
        kitbot = Cfg.kitbot != null ? Cfg.kitbot : "kitbot1";
        boolean doGoto = Cfg.sendGoto != null ? Boolean.parseBoolean(Cfg.sendGoto) : true;

        supply = new ElytraSupply(this);
        tick = 0;
        unmatchedLogAt = 0;
        fatalReason = null;
        chatQueue.clear();
        chatCooldown = 0;
        tpaWait.clear();
        tpaGot = false;
        visited.clear();
        pickFuture = null;
        startFallback = null;

        if (!startupChecks()) return;
        if (Cfg.dynamicFpsOff) { String m = DynamicFps.turnOff(); if (m != null) log(m); }
        { String m = FpsLimit.apply(Cfg.fpsLimit); if (m != null) log(m); }

        Highway h = null;
        if (!Cfg.isAuto()) {
            // "NE" = paved, "dugNE" = dug: the same name is sent with $goto, so goto and scanning always agree
            Highway.Choice c = Cfg.manualHighway();
            if (c == null) {
                error("Bad highway name in thm-bot.properties: " + Cfg.highway);
                toggle();
                return;
            }
            h = new Highway(c.dir(), c.dug(), manualObsidian(), flip);
        }

        if (Cfg.pickAtStart()) {
            // ask the API which highway to do; the configured one is only the backup if the API cannot be reached
            log("asking the THM API for an unfinished highway with no workers"
                + (h != null ? " (backup if it is unreachable: " + h.name() + ")" : ""));
            startFallback = h;
            startFallbackGoto = doGoto;
            startPick();
            return;
        }
        beginHighway(h, doGoto);
    }

    private static boolean manualObsidian() {
        return Cfg.obsidian != null ? Boolean.parseBoolean(Cfg.obsidian) : true;
    }

    /**
     * Checks everything the bot needs (VolytraFly, settings file, elytras...) and prints the result in chat.
     * @return false when something required is missing: the bot does not start.
     */
    private boolean startupChecks() {
        Requirements.Result r;
        try {
            r = Requirements.check();
        } catch (RuntimeException | LinkageError e) {
            warning("startup checks could not run (" + e + ") - starting anyway");
            return true;
        }
        for (String w : r.warnings()) warning("check: " + w);
        if (r.ok()) {
            log("startup checks passed" + (r.warnings().isEmpty() ? "" : " (" + r.warnings().size() + " warning(s) above)"));
            return true;
        }
        for (String e : r.errors()) error("MISSING: " + e);
        error("Not starting: fix the " + r.errors().size() + " problem(s) above in " + Cfg.file().getFileName()
            + " / your mods folder, then turn the bot on again.");
        if (Cfg.autostart) finishRun("startup checks failed"); // headless: do not sit there doing nothing
        else toggle();
        return false;
    }

    /** Resets everything that belongs to one highway run and starts it (with $goto first, or from here). */
    private void beginHighway(Highway h, boolean doGoto) {
        hw = h;
        startFallback = null;
        visited.add(ThmApi.key(h.dir, h.dug));
        scanner = new HighwayScanner(hw, hw.dug ? Cfg.dugFloorY : Cfg.paveFloorY);
        gotoTries = 0;
        gotoWaiting = false;
        kitTpName = null;
        supplyTried = false;
        vfConfigured = false;
        relaunches = 0;
        updateFails = 0;
        updating = false;
        headingBad = 0;
        notFlying = 0;
        tpaWait.clear();
        tpaGot = false;

        log(String.format("%s: direction (%d,%d) %s%s", hw.name(), hw.sx, hw.sz,
            hw.dug ? "DIG" : hw.obsidian ? "PAVE+OBI" : "PAVE", hw.flip ? " (E/W flipped)" : ""));
        state = doGoto ? State.GOTO_WAIT_TPA : State.PREP;
    }

    // ── THM API: choose the next highway ────────────────────────────────────
    private void startPick() {
        pickTries = 1;
        pickRetryAt = 0;
        pickFuture = ThmApi.fetch();
        state = State.PICKING;
    }

    private void tickPicking() {
        if (pickRetryAt > 0) {
            if (tick < pickRetryAt) return;
            pickRetryAt = 0;
            pickFuture = ThmApi.fetch();
            return;
        }
        if (pickFuture == null || !pickFuture.isDone()) return;
        ThmApi.Snapshot snap;
        try {
            snap = pickFuture.join();
        } catch (RuntimeException e) {
            pickFuture = null;
            Throwable c = e.getCause() != null ? e.getCause() : e;
            if (pickTries >= Cfg.apiRetries) {
                if (startFallback != null) {
                    warning("THM API unreachable (" + c.getMessage() + ") - flying the backup highway " + startFallback.name()
                        + " from thm-bot.properties instead");
                    beginHighway(startFallback, startFallbackGoto);
                    return;
                }
                fatal("THM API unreachable: " + c.getMessage());
                return;
            }
            pickTries++;
            warning("THM API failed (" + c.getMessage() + "), retrying in 30 s (" + pickTries + "/" + Cfg.apiRetries + ")");
            pickRetryAt = tick + 600;
            return;
        }
        pickFuture = null;
        pickTries = 1;
        rememberOtherWorkers(snap);
        List<String> why = new ArrayList<>();
        long[] wait = new long[1];
        ThmApi.Pick pick = ThmApi.pickNext(snap, visited, flip, why, wait);
        for (String w : why) log("pick: " + w);
        if (pick == null && wait[0] > 0) {
            // every free highway was updated less than highway-cooldown-minutes ago: wait instead of flying one again.
            // Ask again after at most 5 minutes, in case the API shows something new.
            long waitMs = Math.min(wait[0] + 5_000, 5 * 60_000L);
            info("All free highways were updated recently. The next one comes off cooldown in "
                + Cooldowns.pretty(wait[0]) + ". Asking THM again in " + Cooldowns.pretty(waitMs) + ".");
            pickRetryAt = tick + (int) (waitMs / 50);
            return;
        }
        if (pick == null) { finishRun("no incomplete highway without workers left"); return; }
        log("next highway: " + pick.highway().name() + " (" + pick.reason() + ")");
        beginHighway(pick.highway(), true); // always $goto: we are wherever the last highway ended
    }

    /**
     * Highways other players are working on right now count as updated by them, so they go on cooldown too.
     * Our own name is left out, so a bot that reconnects can still carry on with its own highway.
     */
    private void rememberOtherWorkers(ThmApi.Snapshot snap) {
        String me = mc.player != null ? mc.player.getName().getString() : "";
        long now = System.currentTimeMillis();
        for (Map.Entry<String, List<ThmApi.Worker>> e : snap.workers().entrySet()) {
            for (ThmApi.Worker w : e.getValue()) {
                if (w.username().equalsIgnoreCase(me)) continue;
                long t = w.timestamp() > 0 && w.timestamp() <= now ? w.timestamp() : now;
                Cooldowns.mark(e.getKey(), t);
            }
        }
    }

    /** One highway is finished: carry on with the next one from the API, or stop. */
    private void highwayDone(String msg) {
        log("done: " + msg);
        if (hw != null) {
            Cooldowns.mark(ThmApi.key(hw.dir, hw.dug), System.currentTimeMillis());
            if (Cfg.highwayCooldownMs > 0)
                log(hw.name() + " will not be picked again for " + Cooldowns.pretty(Cfg.highwayCooldownMs));
        }
        if (Cfg.autoNext) {
            startPick();
        } else {
            finishRun(msg);
        }
    }

    @Override
    public void onDeactivate() {
        if (mc.options != null) mc.options.keyJump.setDown(false);
        if (state == State.FLYING || state == State.TAKEOFF) disarmFlight();
        pickFuture = null;
        state = State.DONE;
        restoreFps();
    }

    /** Puts Dynamic FPS and the player's Max Framerate back the way they were before the bot started. */
    private static void restoreFps() {
        DynamicFps.restore();
        FpsLimit.restore();
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Helpers used by ElytraSupply
    // ═════════════════════════════════════════════════════════════════════════
    public void log(String msg) { info(msg); }

    public void queueChat(String msg) { chatQueue.addLast(msg); }

    public void armTpaWait(Collection<String> names) {
        tpaWait.clear();
        for (String n : names) tpaWait.add(n.toLowerCase());
        tpaGot = false;
    }

    public boolean pollTpa() {
        if (!tpaGot) return false;
        tpaGot = false;
        return true;
    }

    public static int elytraLeft(ItemStack s) {
        return s.getMaxDamage() - s.getDamageValue();
    }

    /** Elytras that still have more than elytra-swap-at uses left: inventory plus the worn one. */
    public int usableElytra() {
        int n = spareElytra();
        ItemStack worn = mc.player.getItemBySlot(EquipmentSlot.CHEST);
        if (worn.getItem() == Items.ELYTRA && elytraLeft(worn) > Cfg.elytraSwapAt) n++;
        return n;
    }

    private int spareElytra() {
        int n = 0;
        for (int i = 0; i < 36; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.getItem() == Items.ELYTRA && elytraLeft(s) > Cfg.elytraSwapAt) n++;
        }
        return n;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Chat: tpa accept + outgoing queue
    // ═════════════════════════════════════════════════════════════════════════
    @EventHandler
    private void onMessage(ReceiveMessageEvent event) {
        // ChatFilter skips our own notices (and anything printed while handling a line), so nothing printed
        // here can come back as a new chat line and loop
        ChatFilter.handle(event.getMessage().getString(), this::onChatLine);
    }

    private void onChatLine(String line) {
        if (followGoto(line)) return;
        // "KitBot1 whispers: Going to highway E, please wait to teleport" is only an info line, and a whisper
        // is typed by a player, so it must never be read as a teleport request
        if (ChatFilter.isWhisper(line)) {
            if (kitbotOnItsWay(line)) return;
            if (line.toLowerCase(Locale.ROOT).contains("teleport"))
                ThmBotAddon.LOG.info("[thm] kitbot info: {}", ChatFilter.shorten(line));
            return;
        }
        for (Pattern p : TPA_PATTERNS) {
            Matcher m = p.matcher(line);
            if (!m.find()) continue;
            String name = m.group(1);
            String allowed = null;
            for (String a : Cfg.tpaAllow) if (a.equalsIgnoreCase(name)) allowed = a;
            if (allowed == null) { log("ignoring tp request from " + name); return; }
            log("tp request from " + allowed + " -> /tpy");
            chatQueue.addFirst("/tpy " + allowed);
            if (tpaWait.contains(allowed.toLowerCase())) tpaGot = true;
            return;
        }
        String low = line.toLowerCase();
        if ((low.contains("teleport") || low.contains("tpa")) && !low.startsWith("<") && tick >= unmatchedLogAt) {
            // debug note: log file only (never chat), at most once every 5 s, cut to 200 characters
            unmatchedLogAt = tick + 100;
            ThmBotAddon.LOG.info("[thm] unmatched teleport line (add a pattern if it was a request): {}", ChatFilter.shorten(line));
        }
    }

    /**
     * Someone (usually you, by hand) sent "$goto dugSE" to the kitbot and the server showed it in chat:
     * take over that highway and its type (dug or paved) and wait for kitbot's teleport.
     * Our own $goto shows up here too; it names the highway we already fly, so nothing changes.
     * Public chat ("<name> ...") is ignored, so other players cannot steer the bot.
     * @return true when the line was a $goto that switched the highway
     */
    private boolean followGoto(String line) {
        if (!Cfg.followGotoInChat || hw == null && state != State.PICKING) return false;
        if (line.startsWith("<") || !line.toLowerCase(Locale.ROOT).contains(kitbot.toLowerCase(Locale.ROOT))) return false;
        Matcher m = gotoPattern().matcher(line);
        if (!m.find()) return false;
        Highway.Choice c = Highway.parse(m.group(1));
        if (c == null) return false;
        if (hw != null && hw.dir == c.dir() && hw.dug == c.dug()) return false; // the highway we already do
        if (state == State.RESUPPLY || state == State.DONE) {
            log("saw \"" + m.group().trim() + "\" in chat, but the bot is busy restocking elytras - ignoring it");
            return false;
        }
        log("saw \"" + m.group().trim() + "\" in chat - switching to " + c + " (" + (c.dug() ? "dug" : "paved") + ")");
        if (state == State.FLYING || state == State.TAKEOFF || state == State.LANDING) {
            mc.options.keyJump.setDown(false);
            disarmFlight();
        }
        pickFuture = null;
        pickRetryAt = 0;
        boolean obi = c.dug() ? false : hw != null && !hw.dug ? hw.obsidian : manualObsidian();
        beginHighway(new Highway(c.dir(), c.dug(), obi, flip), true);
        // the $goto was already sent: just wait for kitbot's tpa (after 60 s the bot sends it again itself)
        gotoTries = 1;
        armTpaWait(List.of(kitbot));
        gotoWaiting = true;
        gotoDeadline = tick + 20 * 60;
        return true;
    }

    /**
     * kitbot answered our $goto with "Going to highway dugNW, please wait to teleport": get ready to teleport to
     * it (kitbot-teleport setting). Only whispers from kitbot or a name in tpa-allow count, and only while the
     * bot is waiting for the $goto teleport. Nothing from the chat line is printed back to chat.
     * @return true when the line was that whisper
     */
    private boolean kitbotOnItsWay(String line) {
        Matcher m = KITBOT_GOING.matcher(line);
        if (!m.find()) return false;
        String who = m.group(1);
        boolean known = who.equalsIgnoreCase(kitbot);
        for (String a : Cfg.tpaAllow) if (a.equalsIgnoreCase(who)) known = true;
        if (!known) {
            ThmBotAddon.LOG.info("[thm] ignoring \"going to highway\" whisper from a name not in tpa-allow");
            return true;
        }
        if (state != State.GOTO_WAIT_TPA || Cfg.kitbotTeleport.equals("off")) return true;
        Highway.Choice c = Highway.parse(m.group(2));
        kitTpName = who;
        kitTpTries = 0;
        kitTpFrom = mc.player.position();
        kitTpNextAt = tick + Cfg.kitbotTpaDelayTicks;
        gotoWaiting = true;
        gotoDeadline = Math.max(gotoDeadline,
            tick + Cfg.kitbotTpaDelayTicks + Cfg.kitbotTpaRetryTicks * Cfg.kitbotTpaTries + 20 * 15);
        log("kitbot is taking us to " + (c != null ? c.toString() : hw.name()) + ", teleporting to " + who
            + " in " + Cfg.kitbotTpaDelayTicks / 20 + " s (" + Cfg.kitbotTeleport + ")");
        return true;
    }

    /** Sends the next /tpa (and/or /tpy) to the kitbot that is taking us to the highway. */
    private void tickKitbotTeleport() {
        if (kitTpName == null || tick < kitTpNextAt || kitTpTries >= Cfg.kitbotTpaTries) return;
        kitTpTries++;
        kitTpNextAt = tick + Cfg.kitbotTpaRetryTicks;
        String mode = Cfg.kitbotTeleport;
        if (mode.equals("accept") || mode.equals("both")) queueChat("/tpy " + kitTpName);
        if (mode.equals("tpa") || mode.equals("both")) queueChat("/tpa " + kitTpName);
        log("teleport to " + kitTpName + " (try " + kitTpTries + "/" + Cfg.kitbotTpaTries + ")");
    }

    /** Finds "$goto NE" / "$goto dugNE" (any case) and captures the highway name. */
    private static Pattern gotoPattern() {
        String prefix = Cfg.gotoDugPrefix.isBlank() ? "dug" : Cfg.gotoDugPrefix.trim();
        return Pattern.compile(Pattern.quote(Cfg.gotoCommand.trim()) + "\\s+((?:" + Pattern.quote(prefix)
            + ")?\\s*(?:NE|NW|SE|SW|N|S|E|W))\\b", Pattern.CASE_INSENSITIVE);
    }

    private void pumpChat() {
        if (chatCooldown > 0) { chatCooldown--; return; }
        String msg = chatQueue.pollFirst();
        if (msg == null) return;
        ChatUtils.sendPlayerMsg(msg, false);
        chatCooldown = Cfg.chatDelayTicks;
    }

    // ═════════════════════════════════════════════════════════════════════════
    //  Main tick
    // ═════════════════════════════════════════════════════════════════════════
    @EventHandler
    private void onTick(TickEvent.Pre event) {
        if (mc.player == null || mc.level == null || state == State.DONE) return;
        tick++;
        pumpChat();
        if (Cfg.inventoryEveryTicks > 0 && tick % Cfg.inventoryEveryTicks == 0) cleanInventory();

        switch (state) {
            case PICKING -> tickPicking();
            case GOTO_WAIT_TPA -> tickGotoTpa();
            case GOTO_WAIT_TP -> tickGotoTp();
            case PREP_WAIT -> { if (tick >= waitUntil) state = State.PREP; }
            case PREP -> tickPrep();
            case RESUPPLY -> {
                if (supply.tick()) {
                    if (usableElytra() == 0) fatal("out of elytras and no resupply worked");
                    else { state = State.PREP_WAIT; waitUntil = tick + 20; }
                }
            }
            case TAKEOFF -> tickTakeoff();
            case FLYING -> tickFlying();
            case LANDING -> tickLanding();
            case END_UPDATES -> tickEndUpdates();
            default -> {}
        }
    }

    // ── going to the highway ────────────────────────────────────────────────
    private void tickGotoTpa() {
        if (!gotoWaiting) {
            if (gotoTries >= 3) { fatal("kitbot never answered $goto"); return; }
            gotoTries++;
            log(Cfg.gotoCommand + " " + hw.name() + " (attempt " + gotoTries + "/3)");
            armTpaWait(List.of(kitbot));
            queueChat("/w " + kitbot + " " + Cfg.gotoCommand + " " + hw.name());
            gotoWaiting = true;
            gotoDeadline = tick + 20 * 60;
        } else if (kitTpName != null && mc.player.position().distanceTo(kitTpFrom) > 64) {
            // our /tpa to the kitbot (or its own request) went through: we are at the highway now
            log("teleported to " + kitTpName);
            kitTpName = null;
            state = State.PREP_WAIT;
            waitUntil = tick + 100; // let the chunks load
        } else if (pollTpa()) {
            kitTpName = null;
            gotoStart = mc.player.position();
            state = State.GOTO_WAIT_TP;
            gotoDeadline = tick + 20 * 25;
        } else if (tick >= gotoDeadline) {
            gotoWaiting = false;
            kitTpName = null;
        } else {
            tickKitbotTeleport();
        }
    }

    private void tickGotoTp() {
        if (mc.player.position().distanceTo(gotoStart) > 64) {
            state = State.PREP_WAIT;
            waitUntil = tick + 100; // let the chunks load
        } else if (tick >= gotoDeadline) {
            warning("accepted the tpa but did not move - continuing from here");
            state = State.PREP_WAIT;
            waitUntil = tick + 60;
        }
    }

    // ── checks before takeoff ───────────────────────────────────────────────
    private void tickPrep() {
        double x = mc.player.getX(), z = mc.player.getZ();
        if (Cfg.requireNether && PlayerUtils.getDimension() != Dimension.Nether) { fatal("not in the nether"); return; }

        double lat = hw.lateral(x, z), prog = hw.progress(x, z);
        log(String.format("at x=%.0f y=%.0f z=%.0f | progress %.0f, %.1f off the axis", x, mc.player.getY(), z, prog, lat));
        if (Math.abs(lat) > Cfg.maxStartLateral) { fatal("not on the " + hw.name() + " highway axis (" + (int) lat + " blocks off)"); return; }
        if (prog < -20) { fatal("wrong side of spawn for " + hw.name()); return; }

        if (Cfg.engineHighwayMode) {
            int[] p = Highway.predictVolytraDirection(x, z);
            if (p[0] != hw.sx || p[1] != hw.sz) {
                fatal(String.format("VolytraFly would fly (%d,%d) from here but %s is (%d,%d)", p[0], p[1], hw.name(), hw.sx, hw.sz));
                return;
            }
        }
        if (usableElytra() < Cfg.elytraWantAtStart && !supplyTried) {
            supplyTried = true;
            supply.start();
            state = State.RESUPPLY;
            return;
        }
        if (usableElytra() == 0) { fatal("no usable elytra"); return; }
        state = State.TAKEOFF;
        takeoffTicks = 0;
    }

    // ── VolytraFly control ──────────────────────────────────────────────────
    @SuppressWarnings({"unchecked", "rawtypes"})
    private static boolean set(Module m, String name, Object value) {
        Setting s = m.settings.get(name);
        if (s == null) return false;
        if (value instanceof String str) return s.parse(str);
        try { s.set(value); return true; } catch (ClassCastException e) { return false; }
    }

    private Module vf() { return Modules.get().get("volytra-fly"); }

    /** Everything except the flight engine itself; the engine is armed once we are gliding. */
    private boolean configureVolytra() {
        Module m = vf();
        if (m == null) { error("VolytraFly is not installed (module \"volytra-fly\" not found)."); return false; }
        set(m, "elytra-replace", true);
        set(m, "replace-durability", Cfg.elytraSwapAt);
        set(m, "chest-swap", "Always");
        set(m, "auto-take-off", true);
        set(m, "no-crash", true);
        set(m, "autohighway", false);
        set(m, "auto-pilot", false);
        if (m.isActive()) m.toggle(); // re-activate so chest-swap puts an elytra on
        m.toggle();
        return true;
    }

    private void armFlight() {
        Module m = vf();
        if (m == null) return;
        if (Cfg.engineHighwayMode) {
            set(m, "highway-direction", "AwayFromCentre");
            set(m, "autohighway", true);
        } else {
            set(m, "auto-pilot", true);
        }
    }

    private void disarmFlight() {
        Module m = vf();
        if (m == null) return;
        set(m, "autohighway", false);
        set(m, "auto-pilot", false);
    }

    // ── takeoff ─────────────────────────────────────────────────────────────
    private void tickTakeoff() {
        if (!vfConfigured) {
            if (!configureVolytra()) { fatal("VolytraFly not available"); return; }
            vfConfigured = true;
        }
        if (mc.player.isFallFlying()) {
            mc.options.keyJump.setDown(false);
            armFlight();
            state = State.FLYING;
            flightStart = tick;
            lastUpdateTick = tick;
            notFlying = 0;
            headingBad = 0;
            stuckTick = tick;
            stuckProg = hw.progress(mc.player.getX(), mc.player.getZ());
            log("airborne - " + (Cfg.engineHighwayMode ? "VolytraFly Autohighway armed" : "autopilot + steering"));
            return;
        }
        // VolytraFly's auto-take-off jumps and opens the elytra after jump is held for 8 ticks
        takeoffTicks++;
        mc.options.keyJump.setDown((takeoffTicks % 260) < 220);
        if (takeoffTicks > 260 * 4) fatal("could not take off");
    }

    // ── flying ──────────────────────────────────────────────────────────────
    private void tickFlying() {
        if (fatalReason != null) { beginLanding(LandReason.FATAL); return; }

        if (!mc.player.isFallFlying()) {
            if (++notFlying > 40) {
                notFlying = 0;
                if (++relaunches > 6) { fatal("keeps falling out of flight"); return; }
                log("lost flight, relaunching (" + relaunches + ")");
                disarmFlight();
                state = State.TAKEOFF;
                takeoffTicks = 0;
            }
            return;
        }
        notFlying = 0;

        final double x = mc.player.getX(), z = mc.player.getZ();
        final double prog = hw.progress(x, z), lat = hw.lateral(x, z);
        final Vec3 v = mc.player.getDeltaMovement();
        final double hs = Math.hypot(v.x(), v.z());

        if (!Cfg.engineHighwayMode) {
            double tx = hw.dx * (prog + Cfg.lookahead) - x, tz = hw.dz * (prog + Cfg.lookahead) - z;
            mc.player.setYRot((float) Math.toDegrees(Math.atan2(-tx, tz)));
        }

        // ── direction verification (1 Hz) ──
        if (tick % 20 == 0) {
            if (Cfg.requireNether && PlayerUtils.getDimension() != Dimension.Nether) { fatal("left the nether"); return; }
            if (hs > 0.3) {
                double err = hw.headingError(v.x(), v.z());
                headingBad = err > Cfg.maxHeadingError ? headingBad + 1 : 0;
                if (headingBad >= Cfg.headingBadLimit) {
                    fatal(String.format("flying %s but %s was expected (%.0f deg off)", hw.compass(v.x(), v.z()), hw.name(), err));
                    return;
                }
            }
            if (Math.abs(lat) > Cfg.abortLateral) { fatal(String.format("%.0f blocks off the highway axis", lat)); return; }
            if (tick % 100 == 0) {
                log(String.format("heading=%s want=%s lat=%.1f prog=%.0f y=%.1f v=%.1f b/s maxOk=%d",
                    hw.compass(v.x(), v.z()), hw.dir.name(), lat, prog, mc.player.getY(), hs * 20, scanner.maxOk));
            }
            if (tick - stuckTick >= Cfg.stuckWindowTicks) {
                if (prog - stuckProg < Cfg.stuckMinProgress) { fatal("not making progress along the highway"); return; }
                stuckTick = tick;
                stuckProg = prog;
            }
        }

        // ── problem scan / end of highway (every 30 ticks) ──
        if (tick % 30 == 0) {
            try { scan(prog); } catch (RuntimeException e) { log("scan error: " + e); }
            if (scanner.maxOk < 0 && tick - flightStart > Cfg.noHighwayAfterTicks) {
                fatal("never saw a highway under the flight path - wrong place?");
                return;
            }
        }
        if (scanner.hasEnd() && prog >= scanner.endK * hw.len - Cfg.landBeforeEnd) {
            log("end of " + hw.name() + " reached - landing");
            beginLanding(LandReason.END);
            return;
        }

        // ── elytra upkeep (1 Hz, offset) ──
        if (tick % 20 == 10) {
            ItemStack worn = mc.player.getItemBySlot(EquipmentSlot.CHEST);
            int left = worn.getItem() == Items.ELYTRA ? elytraLeft(worn) : 0;
            if (spareElytra() == 0 && left <= Cfg.resupplyWornBelow) {
                log("worn elytra low (" + left + ") and no spares - landing to resupply");
                beginLanding(LandReason.RESUPPLY);
                return;
            }
        }

        // ── $update every 4 minutes ──
        if (!updating && tick - lastUpdateTick >= Cfg.updateEveryTicks) {
            updating = true;
            lastUpdateTick = tick;
            armTpaWait(List.of(kitbot));
            queueChat("/w " + kitbot + " $update " + hw.name());
            updateDeadline = tick + Cfg.updateReplyTicks;
        }
        if (updating) {
            if (pollTpa()) { updating = false; updateFails = 0; log("update ok"); }
            else if (tick >= updateDeadline) {
                updating = false;
                if (++updateFails >= Cfg.updateMaxFails) fatal("$update got no tpa " + Cfg.updateMaxFails + " times in a row");
                else warning("update got no tpa (" + updateFails + "/" + Cfg.updateMaxFails + ")");
            }
        }
    }

    private void scan(double prog) {
        List<HighwayScanner.Problem> problems = scanner.update(prog, Cfg.scanBehind, Cfg.scanAhead, Cfg.endConfirm);
        if (problems.isEmpty()) return;
        Map<Long, List<HighwayScanner.Problem>> byChunk = new LinkedHashMap<>();
        for (HighwayScanner.Problem p : problems) {
            long key = ((long) (p.x() >> 4) << 32) ^ ((p.z() >> 4) & 0xffffffffL);
            byChunk.computeIfAbsent(key, k -> new ArrayList<>()).add(p);
        }
        for (List<HighwayScanner.Problem> list : byChunk.values()) {
            HighwayScanner.Problem first = list.get(0);
            warning("PROBLEM " + list.get(0) + (list.size() > 1 ? " (+" + (list.size() - 1) + " more in this chunk)" : ""));
            Path f = ChunkSaver.save(first.x() >> 4, first.z() >> 4, hw.name(), list, Cfg.saveCooldownMs);
            if (f != null) info("saved 3x3 chunks -> " + f);
        }
    }

    // ── landing ─────────────────────────────────────────────────────────────
    private void beginLanding(LandReason reason) {
        landReason = reason;
        state = State.LANDING;
        landTicks = 0;
        grounded = 0;
        disarmFlight();
        Module m = vf();
        if (m != null && m.isActive()) m.toggle(); // stop VolytraFly pushing us forward
        mc.options.keyUp.setDown(false);
        mc.options.keyJump.setDown(false);
    }

    private void tickLanding() {
        landTicks++;
        if (fatalReason != null) landReason = LandReason.FATAL;
        mc.player.setXRot(12f); // glide gently down
        if (mc.player.onGround()) grounded++; else grounded = 0;
        if (grounded < 6 && landTicks < 600) return;

        switch (landReason) {
            case END -> { state = State.END_UPDATES; endTry = 0; endWaiting = false; endNextAt = tick + 40; }
            case RESUPPLY -> { supplyTried = true; supply.start(); state = State.RESUPPLY; vfConfigured = false; }
            case FATAL -> finishRun(fatalReason == null ? "stopped" : fatalReason);
        }
    }

    // ── end of highway: $update 6 times, 1 minute apart ─────────────────────
    private void tickEndUpdates() {
        if (endWaiting) {
            if (pollTpa()) {
                log("end-of-highway update ok");
                if (Cfg.endStopOnSuccess) { highwayDone("finished " + hw.name()); return; }
                endWaiting = false;
                endNextAt = tick + Cfg.endIntervalTicks;
            } else if (tick >= endDeadline) {
                endWaiting = false;
                endNextAt = Math.max(tick, endNextAt);
            }
        } else if (tick >= endNextAt) {
            if (endTry >= Cfg.endTries) { highwayDone("finished " + hw.name() + " (no update confirmed)"); return; }
            endTry++;
            log("end-of-highway update " + endTry + "/" + Cfg.endTries);
            armTpaWait(List.of(kitbot));
            queueChat("/w " + kitbot + " $update " + hw.name());
            endWaiting = true;
            endDeadline = tick + Cfg.updateReplyTicks;
            endNextAt = tick + Cfg.endIntervalTicks;
        }
    }

    // ── inventory ───────────────────────────────────────────────────────────
    private boolean keep(ItemStack s) {
        String path = BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
        if (path.endsWith("shulker_box") || path.endsWith("_pickaxe")) return true;
        if (Cfg.keepHeldItem && s == mc.player.getMainHandItem()) return true;
        if (Cfg.keepSwords && (path.endsWith("_sword") || path.equals("mace"))) return true;
        if (Cfg.keepTools && (path.endsWith("_axe") || path.endsWith("_shovel") || path.equals("shears"))) return true;
        if (Cfg.keepArmor && (path.endsWith("_helmet") || path.endsWith("_chestplate") || path.endsWith("_leggings")
            || path.endsWith("_boots"))) return true;
        for (String k : Cfg.keepItems) {
            if (k.startsWith("*") ? path.endsWith(k.substring(1)) : k.equals(path)) return true;
        }
        return false;
    }

    /** Throws away broken elytras and anything that isn't whitelisted. */
    private void cleanInventory() {
        if (mc.gui.screen() != null || (supply != null && supply.active())) return;
        int drops = 0;
        for (int i = 0; i < 36 && drops < 3; i++) {
            ItemStack s = mc.player.getInventory().getItem(i);
            if (s.isEmpty()) continue;
            boolean broken = Cfg.tossBrokenElytras && s.getItem() == Items.ELYTRA && elytraLeft(s) <= Cfg.elytraTossAt;
            if (broken || (Cfg.tossItems && !keep(s))) {
                log("tossing " + BuiltInRegistries.ITEM.getKey(s.getItem()).getPath() + (broken ? " (broken)" : ""));
                InvUtils.drop().slot(i);
                drops++;
            }
        }
    }

    // ── finishing ───────────────────────────────────────────────────────────
    private void fatal(String why) {
        error("FATAL: " + why);
        fatalReason = why;
        if (state == State.LANDING) landReason = LandReason.FATAL;
        else if (state != State.FLYING && state != State.DONE) finishRun(why);
    }

    private void finishRun(String msg) {
        log("done: " + msg);
        state = State.DONE;
        restoreFps();
        mc.options.keyJump.setDown(false);
        if (Cfg.disconnectOnFinish) {
            Autostart.stoppedOnPurpose(); // so autostart-on-reconnect does not start it all over again
            if (mc.getConnection() != null) mc.getConnection().getConnection().disconnect(Component.literal("[THM Bot] " + msg));
            if (Cfg.quitGameOnFinish) {
                Thread t = new Thread(() -> {
                    try { Thread.sleep(2500); } catch (InterruptedException ignored) {}
                    mc.execute(mc::stop);
                }, "thm-bot-quit");
                t.setDaemon(true);
                t.start();
            }
        } else {
            toggle();
        }
    }
}
