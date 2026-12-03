package com.mechanical.worldgen.region;

/**
 * One region of the region engine: a {@link #SIZE}-block square on a grid of {@link #CELL}-block cells, with every field
 * the world needs there (docs/region-engine-plan.md "Grunden: regionkartan"). Erosion runs over the region plus a
 * {@link #ERODE}-cell margin so droplets near the edge behave; a {@link #BAND}-cell strip of that margin is kept, and
 * {@link RegionEngine} cross-fades neighbouring regions over it, so nothing shows at region borders.
 */
final class RegionMap {
    static final int SIZE = 2048, CELL = 8, N = SIZE / CELL;
    /** Kept margin (cells) on each side: the cross-fade band plus one cell for interpolation. */
    static final int BAND = 16, KEEP = BAND + 1, W = N + 2 * KEEP;
    /** Erosion margin (cells) on each side: more than a droplet's life past the kept band, so the band erodes the same
     *  in this region and in its neighbour, and the cross-fade has nothing to hide. */
    /** Rain shadow grid step (cells). */
    static final int RAIN = 8;
    static final int ERODE = 64, EW = N + 2 * ERODE;
    /** Droplets per cell of the eroded area. */
    static double dropsPerCell = Double.parseDouble(System.getProperty("drops", "1.5"));

    final int rx, rz;
    /** Stored fields, W x W, row-major (index z * W + x); cell (0, 0) sits at block (originX, originZ). */
    final float[] height = new float[W * W], mountain = new float[W * W], coast = new float[W * W],
            hills = new float[W * W], temperature = new float[W * W], humidity = new float[W * W];
    final int originX, originZ;

    /** The rivers near this region (its kept area plus their reach). */
    final RegionRivers rivers;

    RegionMap(WorldShape shape, RiverNetwork network, long seed, int rx, int rz) {
        this(shape, network, seed, rx, rz, dropsPerCell);
    }

    RegionMap(WorldShape shape, RiverNetwork network, long seed, int rx, int rz, double drops) {
        this.rx = rx;
        this.rz = rz;
        originX = rx * SIZE - KEEP * CELL;
        originZ = rz * SIZE - KEEP * CELL;
        int ex0 = rx * SIZE - ERODE * CELL, ez0 = rz * SIZE - ERODE * CELL;
        int reach = (int) RegionRivers.REACH + ERODE * CELL;
        rivers = network.near(rx * SIZE, rz * SIZE, rx * SIZE + SIZE, rz * SIZE + SIZE, reach);
        RegionRivers.Hit hit = new RegionRivers.Hit();
        float[] h = new float[EW * EW], cut = new float[EW * EW], riverFloor = new float[EW * EW];
        WorldShape.Sample s = new WorldShape.Sample();
        int off = ERODE - KEEP;
        for (int z = 0; z < EW; z++) {
            for (int x = 0; x < EW; x++) {
                shape.sample(ex0 + x * CELL, ez0 + z * CELL, s);
                double ground = s.height;
                if (!rivers.isEmpty()) {
                    rivers.nearest(ex0 + x * CELL, ez0 + z * CELL, hit);
                    ground = RegionRivers.valley(ground, hit, s.mountain);
                }
                // erosion may not dig the valley floor below the river's water, or the water would hang in the air
                riverFloor[z * EW + x] = rivers.isEmpty() || hit.dist == Double.MAX_VALUE ? Float.NEGATIVE_INFINITY
                        : (float) ((hit.level + 1 - Math.max(0, hit.dist - 12) * 0.8) / CELL);
                h[z * EW + x] = (float) (ground / CELL);
                // how deep erosion may cut here (blocks): a little in the lowland, deep gullies in the mountains
                cut[z * EW + x] = (float) ((1 + 5 * s.hills * s.hills + 45 * s.mountain) / CELL);
                int kx = x - off, kz = z - off;
                if (kx >= 0 && kz >= 0 && kx < W && kz < W) {
                    int k = kz * W + kx;
                    mountain[k] = (float) s.mountain;
                    coast[k] = (float) s.coast;
                    hills[k] = (float) s.hills;
                    temperature[k] = (float) s.temperature;
                    humidity[k] = (float) s.humidity;
                }
            }
        }
        // rain shadow on a coarse grid (every RAIN cells), bilinear in between: it changes over kilometres
        int rn = W / RAIN + 2;
        float[] rain = new float[rn * rn];
        for (int z = 0; z < rn; z++)
            for (int x = 0; x < rn; x++) {
                double bx = originX + x * RAIN * CELL, bz = originZ + z * RAIN * CELL;
                shape.sample(bx, bz, s);
                rain[z * rn + x] = (float) shape.rain(bx, bz, s.height);
            }
        for (int z = 0; z < W; z++)
            for (int x = 0; x < W; x++) {
                double gx = (double) x / RAIN, gz = (double) z / RAIN;
                int ix = (int) gx, iz = (int) gz;
                double fx = gx - ix, fz = gz - iz;
                int i = iz * rn + ix;
                humidity[z * W + x] += (float) ((rain[i] * (1 - fx) + rain[i + 1] * fx) * (1 - fz)
                        + (rain[i + rn] * (1 - fx) + rain[i + rn + 1] * fx) * fz);
            }
        long regionSeed = Simplex.mix(seed ^ Simplex.mix(rx * 0x632BE59BD9B4E019L + rz * 0x9E3779B97F4A7C15L));
        float[] pre = h.clone();
        Erosion.run(h, EW, (int) (EW * EW * drops), regionSeed);
        float sea = (WorldShape.SEA + 1f) / CELL;
        for (int i = 0; i < h.length; i++) {
            float floor = pre[i] - cut[i];
            if (pre[i] > sea) floor = Math.max(floor, Math.min(pre[i], sea)); // no puddles dug below the sea in dry land
            floor = Math.max(floor, Math.min(pre[i], riverFloor[i]));
            h[i] = Math.max(h[i], floor);
            h[i] = Math.min(h[i], pre[i] + 6f / CELL + cut[i] * 0.5f); // sediment fans, not mounds
        }
        for (int z = 0; z < W; z++)
            for (int x = 0; x < W; x++)
                height[z * W + x] = h[(z + off) * EW + x + off] * CELL;
    }

    /** Bilinear value of a field at a block position inside the kept area. */
    float at(float[] f, double bx, double bz) {
        double gx = (bx - originX) / CELL, gz = (bz - originZ) / CELL;
        int x = Math.max(0, Math.min(W - 2, (int) Math.floor(gx))), z = Math.max(0, Math.min(W - 2, (int) Math.floor(gz)));
        double ox = gx - x, oz = gz - z;
        int i = z * W + x;
        return (float) ((f[i] * (1 - ox) + f[i + 1] * ox) * (1 - oz) + (f[i + W] * (1 - ox) + f[i + W + 1] * ox) * oz);
    }
}
