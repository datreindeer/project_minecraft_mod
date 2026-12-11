package com.mechanical.worldgen;

/** The Old Ward's line as a path to walk along (folklore.Echo): its nearest point to x,z and the point at an arc length. */
public final class WardWalk {
    /** Distance from x,z to the wall's line; out[0] gets the nearest point's arc length. */
    public static double nearest(WardLine line, double x, double z, double[] out) {
        double[] at = new double[4];
        double d = line.nearest(x, z, at);
        out[0] = at[0];
        return d;
    }

    /** {x, z} on the wall at arc length s (wrapping round). */
    public static double[] point(WardLine line, double s) {
        return line.point(s);
    }

    private WardWalk() {}
}
