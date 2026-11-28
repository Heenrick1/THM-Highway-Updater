package com.thmbot;

/**
 * One of the 8 highways (N,S,E,W,NE,NW,SE,SW), optionally a "dug" one, plus the geometry
 * needed to tell where the bot is relative to its axis.
 *
 * World vectors: N = -Z, S = +Z, NE = +X/-Z, NW = -X/-Z, SE = +X/+Z, SW = -X/+Z.
 * E/W follow vanilla (E = +X). The THM guide lists "East -X | West +X" for cardinals, which
 * contradicts its own diagonals, so the E/W flip is a setting.
 */
public final class Highway {
    public enum Dir { N, S, E, W, NE, NW, SE, SW }

    public final Dir dir;
    public final boolean dug;
    public final boolean obsidian;
    public final boolean flip;
    /** Integer step per block column and the matching unit vector. */
    public final int sx, sz;
    public final double dx, dz, len;
    public final boolean diagonal;

    public Highway(Dir dir, boolean dug, boolean obsidian, boolean flipEastWest) {
        this.dir = dir;
        this.dug = dug;
        this.obsidian = obsidian;
        this.flip = flipEastWest;
        int x = 0, z = 0;
        switch (dir) {
            case N -> z = -1;
            case S -> z = 1;
            case E -> x = flipEastWest ? -1 : 1;
            case W -> x = flipEastWest ? 1 : -1;
            case NE -> { x = 1; z = -1; }
            case NW -> { x = -1; z = -1; }
            case SE -> { x = 1; z = 1; }
            case SW -> { x = -1; z = 1; }
        }
        this.sx = x;
        this.sz = z;
        this.len = Math.hypot(x, z);
        this.dx = x / len;
        this.dz = z / len;
        this.diagonal = x != 0 && z != 0;
    }

    /** Name as the kitbot knows it: "NE" or "dugNE" (the "dug" part is goto-dug-prefix in the settings). */
    public String name() {
        return name(dir, dug);
    }

    /** "NE" or "dugNE": the text after $goto / $update for this highway. */
    public static String name(Dir dir, boolean dug) {
        return (dug ? Cfg.gotoDugPrefix : "") + dir.name();
    }

    /** A highway direction plus whether it is the dug one, e.g. what "$goto dugNE" asks for. */
    public record Choice(Dir dir, boolean dug) {
        @Override public String toString() { return name(dir, dug); }
    }

    /**
     * Reads a highway name the way kitbot writes it: "NE" = paved NE, "dugNE" = dug NE.
     * Case and spaces / _ / - between the parts do not matter ("DUG ne", "dug_NE" work too).
     * @return null when the text is not a highway
     */
    public static Choice parse(String text) {
        if (text == null) return null;
        String t = text.trim().replaceAll("[\\s_-]+", "").toUpperCase(java.util.Locale.ROOT);
        boolean dug = false;
        String prefix = Cfg.gotoDugPrefix.trim().toUpperCase(java.util.Locale.ROOT);
        if (!prefix.isEmpty() && t.startsWith(prefix) && t.length() > prefix.length()) {
            dug = true;
            t = t.substring(prefix.length());
        } else if (t.startsWith("DUG") && t.length() > 3) {
            dug = true;
            t = t.substring(3);
        }
        try {
            return new Choice(Dir.valueOf(t), dug);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /** Distance travelled along the axis. */
    public double progress(double x, double z) {
        return x * dx + z * dz;
    }

    /** Signed distance from the axis. */
    public double lateral(double x, double z) {
        return -x * dz + z * dx;
    }

    /** Which of the 8 directions a horizontal vector points to (for logging / verification). */
    public String compass(double vx, double vz) {
        double n = Math.hypot(vx, vz);
        if (n < 1e-6) return "?";
        String best = "?";
        double bd = -2;
        for (Dir d : Dir.values()) {
            Highway h = new Highway(d, false, false, flip);
            double dot = (vx * h.dx + vz * h.dz) / n;
            if (dot > bd) { bd = dot; best = d.name(); }
        }
        return best;
    }

    /** Angle in degrees between a horizontal vector and this highway's direction. */
    public double headingError(double vx, double vz) {
        double n = Math.hypot(vx, vz);
        if (n < 1e-6) return 0;
        double dot = Math.max(-1, Math.min(1, (vx * dx + vz * dz) / n));
        return Math.toDegrees(Math.acos(dot));
    }

    /**
     * Predicts which way VolytraFly's Autohighway flies if armed at (x, z) with "AwayFromCentre":
     * it locks onto the nearest of the four highway lines through the origin and goes outward.
     * Returns the world step {sx, sz}; compare it with this highway's (sx, sz).
     */
    public static int[] predictVolytraDirection(double x, double z) {
        double toXAxis = Math.abs(z);
        double toZAxis = Math.abs(x);
        double toDiag1 = Math.abs(z - x) / Math.sqrt(2);
        double toDiag2 = Math.abs(z + x) / Math.sqrt(2);
        double nearest = Math.min(Math.min(toXAxis, toZAxis), Math.min(toDiag1, toDiag2));
        int dxs, dzs;
        if (nearest == toXAxis) { dxs = 1; dzs = 0; }
        else if (nearest == toZAxis) { dxs = 0; dzs = 1; }
        else if (nearest == toDiag1) { dxs = 1; dzs = 1; }
        else { dxs = 1; dzs = -1; }
        double dot = x * dxs + z * dzs;
        int sign = dot >= 0 ? 1 : -1;
        return new int[] { dxs * sign, dzs * sign };
    }
}
