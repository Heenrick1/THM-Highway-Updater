package com.thmbot;

import meteordevelopment.meteorclient.MeteorClient;
import meteordevelopment.meteorclient.utils.player.PlayerUtils;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.zip.GZIPOutputStream;

import static meteordevelopment.meteorclient.MeteorClient.mc;

/**
 * Saves the 3x3 grid of chunks around a problem chunk to
 * .minecraft/meteor-client/thm-bot/chunks/*.json.gz
 *
 * Format per chunk: a palette (index -> block state string) and a run-length encoded block list
 * [paletteIndex, runLength, ...] in y, z, x order starting at the world's bottom Y.
 */
public final class ChunkSaver {
    private static final Map<Long, Long> LAST_SAVED = new HashMap<>();

    private ChunkSaver() {}

    public static Path save(int cx, int cz, String highway, List<HighwayScanner.Problem> problems, long cooldownMs) {
        long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
        long now = System.currentTimeMillis();
        Long last = LAST_SAVED.get(key);
        if (last != null && now - last < cooldownMs) return null;
        LAST_SAVED.put(key, now);

        StringBuilder sb = new StringBuilder(1 << 20);
        sb.append("{\"time\":\"").append(java.time.Instant.now()).append('"');
        sb.append(",\"dimension\":\"").append(PlayerUtils.getDimension()).append('"');
        sb.append(",\"highway\":\"").append(highway).append('"');
        sb.append(",\"center\":[").append(cx).append(',').append(cz).append(']');
        sb.append(",\"problems\":[");
        for (int i = 0; i < Math.min(problems.size(), 50); i++) {
            if (i > 0) sb.append(',');
            sb.append('"').append(problems.get(i)).append('"');
        }
        sb.append("],\"chunks\":[");

        final int bottom = mc.level.getMinY();
        final int height = mc.level.getHeight();
        boolean first = true;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();

        for (int dz = -1; dz <= 1; dz++) {
            for (int dx = -1; dx <= 1; dx++) {
                int ccx = cx + dx, ccz = cz + dz;
                if (!first) sb.append(',');
                first = false;
                if (!mc.level.getChunkSource().hasChunk(ccx, ccz)) {
                    sb.append("{\"cx\":").append(ccx).append(",\"cz\":").append(ccz).append(",\"loaded\":false}");
                    continue;
                }
                LevelChunk chunk = mc.level.getChunk(ccx, ccz);
                Map<BlockState, Integer> palette = new LinkedHashMap<>();
                StringBuilder rle = new StringBuilder();
                int prev = -1, run = 0;
                for (int y = bottom; y < bottom + height; y++) {
                    for (int z = 0; z < 16; z++) {
                        for (int x = 0; x < 16; x++) {
                            BlockState s = chunk.getBlockState(pos.set((ccx << 4) + x, y, (ccz << 4) + z));
                            Integer idx = palette.get(s);
                            if (idx == null) { idx = palette.size(); palette.put(s, idx); }
                            if (idx == prev) { run++; continue; }
                            if (run > 0) rle.append(prev).append(',').append(run).append(',');
                            prev = idx;
                            run = 1;
                        }
                    }
                }
                if (run > 0) rle.append(prev).append(',').append(run).append(',');
                if (rle.length() > 0) rle.setLength(rle.length() - 1);

                sb.append("{\"cx\":").append(ccx).append(",\"cz\":").append(ccz)
                  .append(",\"loaded\":true,\"minY\":").append(bottom).append(",\"height\":").append(height)
                  .append(",\"order\":\"y,z,x\",\"palette\":[");
                int n = 0;
                for (BlockState s : palette.keySet()) {
                    if (n++ > 0) sb.append(',');
                    sb.append('"').append(s.toString().replace("\\", "\\\\").replace("\"", "\\\"")).append('"');
                }
                sb.append("],\"rle\":[").append(rle).append("]}");
            }
        }
        sb.append("]}");

        try {
            Path dir = MeteorClient.FOLDER.toPath().resolve("thm-bot").resolve("chunks");
            Files.createDirectories(dir);
            Path file = dir.resolve(now + "_" + highway + "_c" + cx + "_" + cz + ".json.gz");
            try (OutputStream out = new GZIPOutputStream(Files.newOutputStream(file))) {
                out.write(sb.toString().getBytes(StandardCharsets.UTF_8));
            }
            return file;
        } catch (IOException e) {
            return null;
        }
    }
}
