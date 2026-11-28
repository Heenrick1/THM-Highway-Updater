package com.thmbot;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.*;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Looks at the blocks of the highway around/ahead of the player.
 *
 * A highway is a sequence of "columns" k = 0, 1, 2 ... where column k sits at (k*sx, k*sz).
 * Each column is classified OK (highway is there) or ABSENT (it isn't), and OK columns are checked for
 * problems: holes, wrong/stray blocks, missing railings and lava. The end of the highway is a long run
 * of loaded ABSENT columns right after the last OK one.
 *
 * Pave layout (floorY = build level): 3 blocks of obsidian in the middle (paving blocks on a plain
 * pave), railings 1 up and 1 out from those 3 (lateral +-2, y+1), 3 blocks of clear air above the
 * middle and 2 above each railing.
 * Dug layout: floor at floorY (5 wide), railings at y+1 on the edges, 4 clear above the middle and
 * 3 above each railing.
 * Diagonals only get the centre column + lava checks (a diagonal staircase has a different cross-section).
 */
public final class HighwayScanner {
    public enum Cell { OK, ABSENT }

    public record Problem(String kind, String block, int x, int y, int z) {
        @Override public String toString() { return kind + ":" + block + "@" + x + "," + y + "," + z; }
    }

    private record Column(Cell state, List<Problem> problems) {}

    private static final Set<Block> PAVE_BLOCKS = Set.of(
        Blocks.OBSIDIAN, Blocks.NETHERRACK, Blocks.BASALT, Blocks.POLISHED_BASALT,
        Blocks.SMOOTH_BASALT, Blocks.BLACKSTONE
    );

    private final Highway hw;
    private final int floorY;
    private final BlockPos.MutableBlockPos mut = new BlockPos.MutableBlockPos();

    public final Map<Integer, Cell> cache = new HashMap<>();
    public int maxOk = -1;
    /** Column index of the last good column once the end is confirmed, else Integer.MIN_VALUE. */
    public int endK = Integer.MIN_VALUE;

    public HighwayScanner(Highway hw, int floorY) {
        this.hw = hw;
        this.floorY = floorY;
    }

    public boolean hasEnd() {
        return endK != Integer.MIN_VALUE;
    }

    /** Scans new columns between (progress - behind) and (progress + ahead). Returns the problems found. */
    public List<Problem> update(double progress, int behindCells, int aheadCells, int endConfirmCells) {
        List<Problem> found = new ArrayList<>();
        int k0 = Math.max(0, (int) Math.floor((progress - behindCells) / hw.len));
        int k1 = (int) Math.ceil((progress + aheadCells) / hw.len);
        for (int k = k0; k <= k1; k++) {
            if (cache.containsKey(k)) continue;
            Column c = scanColumn(k);
            if (c == null) continue; // chunk not loaded yet
            cache.put(k, c.state);
            if (c.state == Cell.OK) maxOk = Math.max(maxOk, k);
            found.addAll(c.problems);
        }
        if (maxOk >= 8) {
            int run = 0;
            for (int k = maxOk + 1; cache.get(k) == Cell.ABSENT; k++) run++;
            if (run >= endConfirmCells) endK = maxOk;
        }
        return found;
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    /** Block state at a position, or null if its chunk isn't loaded. */
    private BlockState at(int x, int y, int z) {
        if (!mc.level.getChunkSource().hasChunk(x >> 4, z >> 4)) return null;
        return mc.level.getBlockState(mut.set(x, y, z));
    }

    private static boolean solid(BlockState s) {
        return s != null && !s.isAir() && s.getFluidState().isEmpty();
    }

    private static boolean air(BlockState s) {
        return s != null && s.isAir();
    }

    private static String id(BlockState s) {
        return s == null ? "unloaded" : BuiltInRegistries.BLOCK.getKey(s.getBlock()).toString();
    }

    private Column scanColumn(int k) {
        final int cx = k * hw.sx, cz = k * hw.sz;
        final int fy = floorY;
        BlockState centerFloor = at(cx, fy, cz);
        if (centerFloor == null) return null;

        // lateral unit step (cardinals only)
        final int nx = hw.sx == 0 ? 1 : 0, nz = hw.sz == 0 ? 1 : 0;
        List<Problem> problems = new ArrayList<>();

        // ── is there a highway here at all? ──
        boolean present;
        if (hw.dug) {
            present = solid(centerFloor) && air(at(cx, fy + 1, cz)) && air(at(cx, fy + 2, cz)) && air(at(cx, fy + 3, cz));
        } else {
            present = PAVE_BLOCKS.contains(centerFloor.getBlock());
            if (!present && !hw.diagonal) {
                for (int l = -1; l <= 1; l += 2) {
                    BlockState s = at(cx + nx * l, fy, cz + nz * l);
                    if (s != null && PAVE_BLOCKS.contains(s.getBlock())) present = true;
                }
            }
        }
        if (!present) return new Column(Cell.ABSENT, problems);

        // ── lava anywhere around the cross-section ──
        for (int l = -3; l <= 3; l++) {
            for (int dy = -1; dy <= 4; dy++) {
                if (hw.diagonal) {
                    for (int m = -3; m <= 3; m++) {
                        BlockState s = at(cx + l, fy + dy, cz + m);
                        if (s != null && s.is(Blocks.LAVA)) problems.add(new Problem("lava", id(s), cx + l, fy + dy, cz + m));
                    }
                } else {
                    int x = cx + nx * l, z = cz + nz * l;
                    BlockState s = at(x, fy + dy, z);
                    if (s != null && s.is(Blocks.LAVA)) problems.add(new Problem("lava", id(s), x, fy + dy, z));
                }
            }
        }

        final int lo = hw.diagonal ? 0 : -1, hi = hw.diagonal ? 0 : 1;

        if (hw.dug) {
            if (!hw.diagonal) {
                for (int l = -2; l <= 2; l++) {
                    int x = cx + nx * l, z = cz + nz * l;
                    BlockState s = at(x, fy, z);
                    if (s != null && !solid(s)) problems.add(new Problem("hole", id(s), x, fy, z));
                }
            }
            for (int l = lo; l <= hi; l++) {
                for (int dy = 1; dy <= 4; dy++) {
                    int x = cx + nx * l, z = cz + nz * l;
                    BlockState s = at(x, fy + dy, z);
                    if (s != null && !s.isAir() && !s.is(Blocks.LAVA)) problems.add(new Problem("stray", id(s), x, fy + dy, z));
                }
            }
            if (!hw.diagonal) {
                for (int l = -2; l <= 2; l += 4) {
                    int x = cx + nx * l, z = cz + nz * l;
                    BlockState rail = at(x, fy + 1, z);
                    if (rail != null && !solid(rail)) problems.add(new Problem("railing", id(rail), x, fy + 1, z));
                    for (int dy = 2; dy <= 4; dy++) {
                        BlockState s = at(x, fy + dy, z);
                        if (s != null && !s.isAir() && !s.is(Blocks.LAVA)) problems.add(new Problem("stray", id(s), x, fy + dy, z));
                    }
                }
            }
        } else {
            for (int l = lo; l <= hi; l++) {
                int x = cx + nx * l, z = cz + nz * l;
                BlockState floor = at(x, fy, z);
                if (floor != null) {
                    boolean ok = hw.obsidian ? floor.is(Blocks.OBSIDIAN) : PAVE_BLOCKS.contains(floor.getBlock());
                    if (!ok) problems.add(new Problem(floor.isAir() ? "hole" : "wrong_block", id(floor), x, fy, z));
                }
                for (int dy = 1; dy <= 3; dy++) {
                    BlockState s = at(x, fy + dy, z);
                    if (s != null && !s.isAir() && !s.is(Blocks.LAVA)) problems.add(new Problem("stray", id(s), x, fy + dy, z));
                }
            }
            if (!hw.diagonal) {
                for (int l = -2; l <= 2; l += 4) {
                    int x = cx + nx * l, z = cz + nz * l;
                    BlockState rail = at(x, fy + 1, z);
                    if (rail != null && !solid(rail)) problems.add(new Problem("railing", id(rail), x, fy + 1, z));
                    for (int dy = 2; dy <= 3; dy++) {
                        BlockState s = at(x, fy + dy, z);
                        if (s != null && !s.isAir() && !s.is(Blocks.LAVA)) problems.add(new Problem("stray", id(s), x, fy + dy, z));
                    }
                }
            }
        }
        return new Column(Cell.OK, problems);
    }
}
