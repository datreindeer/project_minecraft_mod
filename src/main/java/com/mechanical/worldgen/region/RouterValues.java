package com.mechanical.worldgen.region;

/**
 * Turns the region engine's fields into the values vanilla's noise router and biome builder expect
 * (docs/region-engine-plan.md section 4): terrain offset/factor/jaggedness, and the five climate parameters. The
 * climate is built so vanilla's biome table picks sensible biomes for the real geography: continentalness from the
 * continent, erosion from mountains and hills, weirdness from crests, temperature with height, humidity with the coast.
 */
public final class RouterValues {
    public enum Kind { OFFSET, FACTOR, JAGGEDNESS, CONTINENTS, EROSION, RIDGES, TEMPERATURE, VEGETATION, CAPITAL_ROCK }

    /** Spawn forest (plan section 5): inside this radius the climate is Deciduous Forest's, fading out to SPAWN_FADE. */
    static final double SPAWN_CORE = 1200, SPAWN_FADE = 2600;
    /** Deciduous Forest's climate: temperate band, the wetter half of forest humidity, mid inland, calm lowland. */
    static final double SPAWN_T = 0.02, SPAWN_H = 0.05, SPAWN_C = 0.12, SPAWN_E = 0.25, SPAWN_PV = -0.2;

    /** The Capital's biome's temperature: inside its slot (ModBiomes.CAPITAL_SLOT), far from any other land's. */
    static final float CAPITAL_T = com.mechanical.worldgen.ModBiomes.CAPITAL_T;

    private RouterValues() {}

    /** The engine fields of one column. */
    static final class Column {
        double x = Double.NaN, z = Double.NaN;
        RegionEngine engine;
        float height, mountain, coast, hills, temperature, humidity;
        /** The height before the river channel and its banks were carved. */
        float ground;
        /** Calm 3D noise round the Capital (1 inside its walls and over the slope round them, 0 away); in the Capital's biome. */
        float calm;
        /** Whether the town lands' calm is in {@link #calm} yet ({@link RouterValues#calm}). */
        boolean townCalm;
        boolean capital;
        final RegionRivers.Hit river = new RegionRivers.Hit();
    }

    private static final ThreadLocal<Column> LAST = ThreadLocal.withInitial(Column::new);

    public static float get(RegionEngine engine, Kind kind, int x, int z) {
        Column c = LAST.get();
        if (c.x != x || c.z != z || c.engine != engine) {
            engine.column(x, z, c);
            c.x = x;
            c.z = z;
            c.engine = engine;
        }
        return (float) value(engine.shape, kind, c);
    }

    static double value(WorldShape shape, Kind kind, Column col) {
        double h = col.height, m = col.mountain, hills = col.hills;
        double c = col.coast / 25000.0; // back to the continent noise value (WorldShape.sample)
        // the spawn forest's edge wanders by up to a third of its radius, so it is no circle
        double r = Math.sqrt(col.x * col.x + col.z * col.z) * (1 + 0.33 * shape.edgeNoise(col.x, col.z));
        double spawn = com.mechanical.worldgen.MainQuestSetting.enabled ? 1 - WorldShape.smooth(SPAWN_CORE, SPAWN_FADE, r) : 0;
        // mountain biomes follow the real ground: peaks only high up, mountain sides on the slopes below
        double mb = m * WorldShape.smooth(110, 245, h);
        return switch (kind) {
            // depth = offset + (128 - y) / 128, so the ground (depth 0) sits at y = 128 + 128 * offset; the 3D noise
            // lifts the real ground by about 2.5 blocks on average (RegionCheck), taken off here
            case OFFSET -> (h - 2.5 - 128.0) / 128.0;
            // higher = calmer 3D noise: calm lowland, broken cliffs on the crests
            case FACTOR -> {
                double f = Math.max(2.2, 7.0 - 2.0 * hills - 4.8 * m);
                // calm 3D noise along rivers, so it never breaks the banks
                double near = col.river.dist == Double.MAX_VALUE ? 1 : WorldShape.smooth(6, 30, col.river.dist);
                yield f + (9.0 - f) * Math.max(1 - near, calm(col)); // and round the Capital, where its land is laid
            }
            case JAGGEDNESS -> col.river.dist < 30 ? 0 : 0.16 * m * m * (1 - calm(col));
            // dry land is never ocean to the biome table, whatever the continent noise says (mountain islands, raised coasts)
            // low ground right by the sea is vanilla's coast band (beach, stony shore on steep or mountain coasts)
            case CONTINENTS -> lerp(c >= 0 && col.coast < SHORE && h <= WorldShape.SEA + 4 ? -0.15
                    : h > WorldShape.SEA + 2 ? Math.max(continentalness(c), -0.11 + 0.002 * (h - 65)) : continentalness(c), SPAWN_C, spawn);
            case EROSION -> lerp(erosion(h, mb, hills, c, col.humidity), SPAWN_E, spawn);
            case RIDGES -> {
                double pv = lerp(-0.2 + 0.15 * hills + 1.05 * mb, SPAWN_PV, spawn);
                pv = Math.max(-0.95, Math.min(0.99, pv));
                double mag = (1 + pv) / 3; // the lower branch of vanilla's fold: pv = 1 - |3|w| - 2|... at |w| <= 2/3
                if (col.river.dist < 1 && !col.river.lake) mag = 0.02; // vanilla's river biome in the channel
                yield shape.weirdSign(col.x, col.z) * mag;
            }
            // the Capital's biome has a climate of its own no land reaches (ModBiomes.CAPITAL_T)
            case TEMPERATURE -> col.capital ? CAPITAL_T : lerp(temperature(col.temperature, h), SPAWN_T, spawn);
            case VEGETATION -> lerp(humidity(col.humidity, c), SPAWN_H, spawn);
            // max()ed into vanilla's cave entrances (gen_terrain.py): rock over the Capital's laid land, nothing elsewhere
            case CAPITAL_ROCK -> -10 + 12 * calm(col);
        };
    }

    /**
     * The column's calm with the town lands' added, asked only by the 3D-noise kinds: the climate never asks the town sites,
     * so The Old Ward's line (worked out from the climate) can decide which sites stand (TownSites#ward) without a cycle.
     */
    private static float calm(Column col) {
        if (!col.townCalm) {
            col.calm = Math.max(col.calm, col.engine.towns().calm(col.x, col.z));
            col.townCalm = true;
        }
        return col.calm;
    }

    /** How far inland (WorldShape's coast estimate, which runs up to ~4x the real distance on steep coasts) low ground still counts as shore. */
    static final double SHORE = 400;

    /** Vanilla bands: deep ocean below -0.455, ocean to -0.19, coast to -0.11, near inland to 0.03, mid to 0.3, far. */
    static double continentalness(double c) {
        if (c < 0) return Math.max(-1.0, -0.19 + c * 4.0); // never vanilla's mushroom band (below -1.05)
        if (c < 0.006) return -0.19 + 0.08 * c / 0.006; // the shore strip: beaches and stony shores
        return Math.min(1.0, -0.11 + (c - 0.006) * 4.0);
    }

    /** Vanilla bands: E0 below -0.78 peaks, E1 to -0.375 mountain sides, E2/E3 hills to 0.05, E4 plains to 0.45, E6 above 0.55 flat and wet. */
    static double erosion(double h, double m, double hills, double c, double humidity) {
        double e = 0.30 - 0.55 * hills;
        e = Math.min(e, 0.05 - 1.1 * m);
        // low, flat, wet ground next to the sea or in sinks: swamp land
        double wetLow = WorldShape.smooth(0.05, 0.3, humidity) * (1 - WorldShape.smooth(66, 78, h))
                * (1 - WorldShape.smooth(0.1, 0.5, hills)) * (1 - m);
        return e + (0.7 - e) * wetLow;
    }

    /** Colder with height: a full band (about 0.35) per 80 blocks above y 90, so high peaks are snowy everywhere. */
    static double temperature(double t, double h) {
        return t - Math.max(0, h - 90) * 0.0045;
    }

    /** Wetter by the sea, drier far inland. */
    static double humidity(double w, double c) {
        return w + 0.15 * (1 - WorldShape.smooth(0, 0.08, c)) - 0.2 * WorldShape.smooth(0.12, 0.3, c);
    }

    private static double lerp(double a, double b, double t) {
        return a + (b - a) * t;
    }
}
