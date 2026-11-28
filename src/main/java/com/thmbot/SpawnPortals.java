package com.thmbot;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.pathing.PathManagers;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Walks through the nether portals of the spawn lobbies (default 2), one after the other, using Meteor's
 * path manager (Baritone if its jar is installed). Tick-driven: call tick() every game tick until finished().
 *
 * Per portal: wait -> find the portal (the position typed in portal-positions, else the nearest nether_portal
 * block) -> Baritone walks close to it -> the last few blocks are walked by hand right into the middle of the
 * bottom portal block (Baritone's "go to block" goal stops NEXT to the block, which left us standing short of
 * the portal) -> a sudden jump in position (or a new join) means we were teleported -> next portal. A portal that does nothing for portal-timeout-seconds is
 * skipped after portal-retries tries so the bot never gets stuck in the lobby.
 *
 * Progress is kept across joins on the SAME connection (the portals move us between servers behind the proxy).
 * A new connection (a reconnect after a disconnect) always starts the whole lobby walk again from portal 1,
 * because on 6b6t every reconnect lands you back in the first lobby. The server's "enter the server through
 * the portal" line also restarts the walk if we thought we were already done.
 */
public final class SpawnPortals {
    private enum S { WAIT, SEARCH, WALK, DONE }

    private static int through;            // portals completed (survives joins)
    private static long lastThroughMs;

    private S state = S.WAIT;
    private int timer, walkTicks, retries, searchTries;
    private BlockPos target;
    private Vec3 lastPos;
    private boolean manualWalk;   // walking by hand: no Baritone, or the last few blocks into the portal
    private boolean finalApproach; // close to the portal: Baritone is stopped, we walk in by hand

    /** Called on every join. newConnection = a fresh login (first join or a reconnect), not a proxy server switch. */
    public void onJoin(boolean newConnection) {
        if (newConnection || System.currentTimeMillis() - lastThroughMs > 120_000L) through = 0;
        else if (state == S.WALK) { through++; lastThroughMs = System.currentTimeMillis(); }
        stopWalking();
        retries = 0;
        state = through >= Cfg.portalCount ? S.DONE : S.WAIT;
        timer = through == 0 ? Cfg.portalStartDelayTicks : Cfg.portalBetweenDelayTicks;
        lastPos = null;
    }

    /**
     * The server says we are in the lobby (e.g. "Please enter the server through the portal"). If we thought the
     * portals were done, start the lobby walk again from portal 1. Returns true if it restarted.
     */
    public boolean backInLobby() {
        if (!Cfg.portalsEnabled || state != S.DONE) return false; // mid-walk: already handling the lobby
        stopWalking();
        through = 0;
        retries = 0;
        searchTries = 0;
        lastPos = null;
        state = Cfg.portalCount > 0 ? S.WAIT : S.DONE;
        timer = Cfg.portalStartDelayTicks;
        MeteorClient.LOG.info("[thm] server says we are in the lobby: walking through the portals again");
        return state != S.DONE;
    }

    public boolean finished() {
        return !Cfg.portalsEnabled || state == S.DONE;
    }

    public void tick() {
        if (finished() || mc.player == null || mc.level == null) return;
        Vec3 now = mc.player.position();

        switch (state) {
            case WAIT -> {
                if (--timer <= 0) state = S.SEARCH;
            }
            case SEARCH -> {
                if (through >= Cfg.portalCount) { state = S.DONE; return; }
                target = findPortal();
                if (target == null) {
                    if (++searchTries > 30) giveUp("no nether portal within " + Cfg.portalSearchRadius + " blocks");
                    else { state = S.WAIT; timer = 20; } // look again in a second (chunks may still be loading)
                    return;
                }
                searchTries = 0;
                walkTicks = 0;
                finalApproach = false;
                MeteorClient.LOG.info("[thm] portal {}/{}: going to {}", through + 1, Cfg.portalCount, target);
                startWalking();
                state = S.WALK;
            }
            case WALK -> {
                walkTicks++;
                if (lastPos != null && now.distanceTo(lastPos) > Cfg.portalTeleportDistance) {
                    teleported();
                    return;
                }
                if (!finalApproach && horizontalDistance() <= Cfg.portalWalkInDistance) {
                    // Baritone would stop beside the portal: take over and walk into its middle
                    try { PathManagers.get().stop(); } catch (Throwable ignored) {}
                    finalApproach = true;
                    manualWalk = true;
                    MeteorClient.LOG.info("[thm] close to portal {}/{}, walking in", through + 1, Cfg.portalCount);
                }
                if (!finalApproach && walkTicks % 40 == 0) startWalking(); // keep the path alive / re-aim
                if (finalApproach && horizontalDistance() > Cfg.portalWalkInDistance + 3) {
                    finalApproach = false;                          // got pushed away: let Baritone path again
                    startWalking();
                }
                if (manualWalk) aimAndWalk();
                if (walkTicks > Cfg.portalTimeoutTicks) {
                    stopWalking();
                    if (++retries >= Cfg.portalRetries) giveUp("portal at " + target + " did nothing");
                    else { state = S.SEARCH; walkTicks = 0; }
                }
            }
            default -> {}
        }
        lastPos = now;
    }

    private void teleported() {
        stopWalking();
        through++;
        lastThroughMs = System.currentTimeMillis();
        retries = 0;
        lastPos = null;
        MeteorClient.LOG.info("[thm] through portal {}/{}", through, Cfg.portalCount);
        state = through >= Cfg.portalCount ? S.DONE : S.WAIT;
        timer = Cfg.portalBetweenDelayTicks;
    }

    private void giveUp(String why) {
        MeteorClient.LOG.warn("[thm] spawn portals: {} - continuing without them", why);
        stopWalking();
        state = S.DONE;
    }

    /** The portal block to walk into: always the bottom block of a portal column (the one you stand in). */
    private BlockPos findPortal() {
        BlockPos p = null;
        if (through < Cfg.portalPositions.size()) {
            int[] xyz = Cfg.portalPositions.get(through);
            BlockPos typed = new BlockPos(xyz[0], xyz[1], xyz[2]);
            // the typed spot is usually the block you stood on or in: snap to the nearest portal block around it
            p = nearestPortal(typed, 3, 3);
            if (p == null) {
                if (!mc.level.getChunkSource().hasChunk(typed.getX() >> 4, typed.getZ() >> 4)) return null; // not loaded yet
                MeteorClient.LOG.warn("[thm] no portal block near the typed position {}, walking there anyway", typed);
                return typed;
            }
        }
        if (p == null) p = nearestPortal(mc.player.blockPosition(), Cfg.portalSearchRadius, 16);
        if (p == null) return null;
        while (mc.level.getBlockState(p.below()).is(Blocks.NETHER_PORTAL)) p = p.below();
        return p;
    }

    private BlockPos nearestPortal(BlockPos c, int r, int ry) {
        BlockPos best = null;
        double bestD = Double.MAX_VALUE;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            if (!mc.level.getChunkSource().hasChunk((c.getX() + dx) >> 4, (c.getZ() + dz) >> 4)) continue;
            for (int dy = -ry; dy <= ry; dy++) {
                p.set(c.getX() + dx, c.getY() + dy, c.getZ() + dz);
                if (mc.level.getBlockState(p).is(Blocks.NETHER_PORTAL)) {
                    double d = (double) dx * dx + (double) dy * dy + (double) dz * dz;
                    if (d < bestD) { bestD = d; best = p.immutable(); }
                }
            }
        }
        return best;
    }

    private void startWalking() {
        if (target == null) return;
        var pm = PathManagers.get();
        // NopPathManager's name tells us there is no Baritone / Voyager: walk by hand instead
        manualWalk = pm.getName() == null || pm.getName().toLowerCase().contains("nop");
        if (!manualWalk) pm.moveTo(target, false);
    }

    private double horizontalDistance() {
        double dx = target.getX() + 0.5 - mc.player.getX(), dz = target.getZ() + 0.5 - mc.player.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    private void aimAndWalk() {
        if (target == null) return;
        double dx = target.getX() + 0.5 - mc.player.getX(), dz = target.getZ() + 0.5 - mc.player.getZ();
        // in the middle of the portal: stand still and let it teleport us (walking on would carry us out the back)
        if (dx * dx + dz * dz < 0.3 * 0.3) { mc.options.keyUp.setDown(false); return; }
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        mc.options.keyUp.setDown(true);
        if (mc.player.horizontalCollision && mc.player.onGround()) mc.player.jumpFromGround();
    }

    private void stopWalking() {
        try { PathManagers.get().stop(); } catch (Throwable ignored) {}
        if (mc.options != null) mc.options.keyUp.setDown(false);
        manualWalk = false;
        finalApproach = false;
    }
}
