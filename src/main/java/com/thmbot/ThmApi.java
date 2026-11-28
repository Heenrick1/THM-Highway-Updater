package com.thmbot;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.CompletableFuture;

/**
 * Reads the public THM API (https://api.highwaymen.cc, no token needed) and picks the next highway to update.
 *
 *   GET /highway-lengths  ->  {"nether": {"N": {"paved": 12000000, "total": 29999981}, ...}, ...}
 *   GET /status           ->  {"N": {workers: [...]}, "DugN": {workers: [...]}}   (only roads with live workers)
 *
 * Requests run on a background thread and the game thread polls the future, so the game never blocks.
 * The service allows 100 requests per IP per 5 minutes; this class makes 2 per pick.
 */
public final class ThmApi {
    private ThmApi() {}

    private static final HttpClient HTTP = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    /** Mapped lengths of one nether road, in blocks. */
    public record Length(long paved, long total) {}

    /** One live worker from /status: who, and their last heartbeat (Unix ms). */
    public record Worker(String username, long timestamp) {}

    public record Snapshot(Map<Highway.Dir, Length> lengths, Set<String> busyKeys, Map<String, List<Worker>> workers) {}

    public record Pick(Highway highway, String reason) {}

    public static CompletableFuture<Snapshot> fetch() {
        CompletableFuture<JsonObject> lengths = get("/highway-lengths");
        CompletableFuture<JsonObject> status = get("/status");
        return lengths.thenCombine(status, ThmApi::parse);
    }

    private static CompletableFuture<JsonObject> get(String path) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(Cfg.apiUrl + path))
            .timeout(Duration.ofSeconds(15)).header("Accept", "application/json").GET().build();
        return HTTP.sendAsync(req, HttpResponse.BodyHandlers.ofString()).thenApply(r -> {
            if (r.statusCode() != 200) throw new IllegalStateException("GET " + path + " -> HTTP " + r.statusCode());
            JsonElement e = JsonParser.parseString(r.body());
            if (!e.isJsonObject()) throw new IllegalStateException("GET " + path + " did not return an object");
            return e.getAsJsonObject();
        });
    }

    private static Snapshot parse(JsonObject lengthsJson, JsonObject statusJson) {
        Map<Highway.Dir, Length> lengths = new EnumMap<>(Highway.Dir.class);
        JsonElement nether = lengthsJson.get("nether");
        if (nether != null && nether.isJsonObject()) {
            for (Highway.Dir d : Highway.Dir.values()) {
                JsonElement e = nether.getAsJsonObject().get(d.name());
                if (e == null || !e.isJsonObject()) continue; // roads without mapped progress are omitted
                JsonObject o = e.getAsJsonObject();
                long paved = o.has("paved") ? o.get("paved").getAsLong() : 0;
                long total = o.has("total") ? o.get("total").getAsLong() : 0;
                lengths.put(d, new Length(paved, total));
            }
        }
        // /status only lists roads that have at least one live worker; keys are "N" (paved) and "DugN" (dug)
        Set<String> busy = new HashSet<>(statusJson.keySet());
        Map<String, List<Worker>> workers = new HashMap<>();
        for (String k : statusJson.keySet()) {
            List<Worker> list = new ArrayList<>();
            JsonElement road = statusJson.get(k);
            if (road != null && road.isJsonObject()) {
                JsonElement ws = road.getAsJsonObject().get("workers");
                if (ws != null && ws.isJsonArray()) {
                    for (JsonElement w : ws.getAsJsonArray()) {
                        if (!w.isJsonObject()) continue;
                        JsonObject o = w.getAsJsonObject();
                        String name = o.has("username") && o.get("username").isJsonPrimitive() ? o.get("username").getAsString() : "";
                        long ts = 0;
                        try { if (o.has("timestamp")) ts = o.get("timestamp").getAsLong(); } catch (RuntimeException ignored) {}
                        list.add(new Worker(name, ts));
                    }
                }
            }
            workers.put(k, list);
        }
        return new Snapshot(lengths, busy, workers);
    }

    /** Full length of a road in blocks, measured from spawn (see the full-length-* settings). */
    public static long fullLength(Highway.Dir d) {
        boolean diagonal = d == Highway.Dir.NE || d == Highway.Dir.NW || d == Highway.Dir.SE || d == Highway.Dir.SW;
        return diagonal ? Cfg.fullLengthDiagonal : Cfg.fullLengthCardinal;
    }

    /** Is this highway already built to its end? Pave = paved length, dug = mapped length (paved + dug). */
    public static boolean complete(Snapshot s, Highway.Dir d, boolean dug) {
        Length l = s.lengths().get(d);
        if (l == null) return false;
        long have = dug ? l.total() : l.paved();
        return have >= Cfg.completeFraction * fullLength(d);
    }

    public static String key(Highway.Dir d, boolean dug) {
        return (dug ? "Dug" : "") + d.name();
    }

    /**
     * The first highway, in the configured order, that is not complete, has no live workers, has not
     * been visited this session and is not on cooldown (updated less than highway-cooldown-minutes ago).
     * Returns null if there is none. If any highway was skipped only because of the cooldown,
     * {@code waitMs[0]} is set to how long until the first one comes off cooldown (otherwise 0).
     */
    public static Pick pickNext(Snapshot s, Set<String> visited, boolean flip, List<String> log, long[] waitMs) {
        long now = System.currentTimeMillis();
        waitMs[0] = 0;
        for (String mode : Cfg.autoModes) {
            boolean dug = mode.equalsIgnoreCase("dug");
            for (String name : Cfg.autoOrder) {
                Highway.Dir d;
                try { d = Highway.Dir.valueOf(name.toUpperCase()); } catch (IllegalArgumentException e) { continue; }
                String k = key(d, dug);
                Length l = s.lengths().get(d);
                String have = l == null ? "no data" : (dug ? l.total() : l.paved()) + "/" + fullLength(d);
                if (visited.contains(k)) { log.add(k + ": already done this session"); continue; }
                if (complete(s, d, dug)) { log.add(k + ": complete (" + have + ")"); continue; }
                if (s.busyKeys().contains(k)) { log.add(k + ": has workers"); continue; }
                long left = Cooldowns.remainingMs(k, now);
                if (left > 0) {
                    log.add(k + ": updated recently, skipping for " + Cooldowns.pretty(left) + " more");
                    if (waitMs[0] == 0 || left < waitMs[0]) waitMs[0] = left;
                    continue;
                }
                log.add(k + ": FREE (" + have + ")");
                return new Pick(new Highway(d, dug, !dug && Cfg.autoObsidian, flip), k + " " + have);
            }
        }
        return null;
    }
}
