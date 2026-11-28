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
 * Per portal: wait -> find the nearest nether_portal block -> path into it -> a sudden jump in position (or a
 * new join) means we were teleported -> next portal. A portal that does nothing for portal-timeout-seconds is
 * skipped after portal-retries tries so the bot never gets stuck in the lobby.
 *
 * Progress is kept across joins (lobbies may be separate worlds); it resets when the last portal was
 * more than 2 minutes ago, so a reconnect later starts the lobby walk again.
 */
public final class SpawnPortals {
    private enum S { WAIT, SEARCH, WALK, DONE }

    private static int through;            // portals completed (survives joins)
    private static long lastThroughMs;

    private S state = S.WAIT;
    private int timer, walkTicks, retries, searchTries;
    private BlockPos target;
    private Vec3 lastPos;
    private boolean manualWalk;

    /** Called on every join. */
    public void onJoin() {
        if (System.currentTimeMillis() - lastThroughMs > 120_000L) through = 0;
        if (state == S.WALK) { through++; lastThroughMs = System.currentTimeMillis(); }
        stopWalking();
        retries = 0;
        state = through >= Cfg.portalCount ? S.DONE : S.WAIT;
        timer = through == 0 ? Cfg.portalStartDelayTicks : Cfg.portalBetweenDelayTicks;
        lastPos = null;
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
                if (walkTicks % 40 == 0) startWalking();           // keep the path alive / re-aim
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

    private BlockPos findPortal() {
        int r = Cfg.portalSearchRadius, ry = 16;
        BlockPos c = mc.player.blockPosition();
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

    private void aimAndWalk() {
        if (target == null) return;
        double dx = target.getX() + 0.5 - mc.player.getX(), dz = target.getZ() + 0.5 - mc.player.getZ();
        mc.player.setYRot((float) (Math.toDegrees(Math.atan2(dz, dx)) - 90.0));
        mc.options.keyUp.setDown(true);
        if (mc.player.horizontalCollision && mc.player.onGround()) mc.player.jumpFromGround();
    }

    private void stopWalking() {
        try { PathManagers.get().stop(); } catch (Throwable ignored) {}
        if (mc.options != null) mc.options.keyUp.setDown(false);
        manualWalk = false;
    }
}
