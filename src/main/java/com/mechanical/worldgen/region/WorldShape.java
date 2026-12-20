package com.mechanical.worldgen.region;

/**
 * The world-scale shape of the region engine (docs/region-engine-plan.md): continents, mountain chains, hills, plateaus
 * and the large climate zones. Everything here is an analytic function of the position, so it is seamless by itself;
 * the parts that need neighbours (erosion, later rivers) are done per region in {@link RegionMap}.
 * Heights are in blocks (sea level 63).
 */
final class WorldShape {
    static final int SEA = 63;
    /** Highest ground: the final_density top slide runs from 272 to 296 (gen_terrain.py), peaks are softly squeezed below it. */
    static final double SOFT_TOP = 250, TOP_ROOM = 40;

    /** Wavelengths of the climate noise in blocks: they alone set how big biomes are (mountains and rivers do not read them). */
    static final double TEMPERATURE_SIZE = 9000, HUMIDITY_SIZE = 4500, VARIANT_SIZE = 2500;

    /** Land where the continent noise is above this: about 65 % land (plan decision 7), measured with RegionPreview. */
    static double landBias = -0.08;

    private final Simplex continent, warpX, warpZ, chainNoise, chainMask, chainPass, chainWarpX, chainWarpZ, peaks,
            hills, hillDetail, plateau, temperature, humidity, variation, oceans, wind;

    WorldShape(long seed) {
        continent = new Simplex(Simplex.mix(seed + 1));
        warpX = new Simplex(Simplex.mix(seed + 2));
        warpZ = new Simplex(Simplex.mix(seed + 3));
        chainNoise = new Simplex(Simplex.mix(seed + 4));
        chainMask = new Simplex(Simplex.mix(seed + 5));
        chainPass = new Simplex(Simplex.mix(seed + 6));
        chainWarpX = new Simplex(Simplex.mix(seed + 7));
        chainWarpZ = new Simplex(Simplex.mix(seed + 8));
        peaks = new Simplex(Simplex.mix(seed + 9));
        hills = new Simplex(Simplex.mix(seed + 10));
        hillDetail = new Simplex(Simplex.mix(seed + 11));
        plateau = new Simplex(Simplex.mix(seed + 12));
        temperature = new Simplex(Simplex.mix(seed + 13));
        humidity = new Simplex(Simplex.mix(seed + 14));
        variation = new Simplex(Simplex.mix(seed + 15));
        oceans = new Simplex(Simplex.mix(seed + 16));
        wind = new Simplex(Simplex.mix(seed + 17));
    }

    /** All world-scale values at one spot. */
    static final class Sample {
        /** Continent noise minus the land bias: land above 0. */
        double continent;
        /** Estimated distance to the coast in blocks, positive inland, negative out at sea. */
        double coast;
        /** Mountain chain strength, 0 (none) to 1 (the crest of a full chain). */
        double mountain;
        /** Hilliness of the lowland, 0 to 1. */
        double hills;
        /** Ground height in blocks before erosion and rivers. */
        double height;
        /** Climate before height and region effects, about -1 to 1. */
        double temperature, humidity;
    }

    double continent(double x, double z) {
        double wx = x + 3000 * warpX.fbm(x, z, 1 / 7000.0, 3);
        double wz = z + 3000 * warpZ.fbm(x, z, 1 / 7000.0, 3);
        // continents, plus a very large term so some parts of the world are open ocean between continents
        double c = continent.fbm(wx, wz, 1 / 18000.0, 6) + 0.22 * oceans.fbm(x, z, 1 / 80000.0, 2) - landBias;
        // always land round the spawn (plan section 5): at least 0.06 (well inland) out to 2.5 km, fading by 4.5 km
        double near = 1 - smooth(2500, 4500, Math.sqrt(x * x + z * z));
        if (near > 0) c = Math.max(c, c + (0.06 - c) * near);
        return c;
    }

    void sample(double x, double z, Sample s) {
        sample(x, z, s, false);
    }

    /** Smooth ground for the river network: no small hills or crags, so water finds the big valleys, not every dip. */
    double drainHeight(double x, double z) {
        Sample s = new Sample();
        sample(x, z, s, true);
        return s.height;
    }

    /** Ground height before erosion and rivers. */
    double groundHeight(double x, double z) {
        Sample s = new Sample();
        sample(x, z, s, false);
        return s.height;
    }

    double humidityAt(double x, double z) {
        return 1.6 * humidity.fbm(x + 777, z, 1 / HUMIDITY_SIZE, 4);
    }

    void sample(double x, double z, Sample s, boolean coarse) {
        double c = continent(x, z);
        s.continent = c;
        // a rough distance to the coast for climate and fading, straight from the noise value (no creases): the
        // continent noise rises by about 0.1 per 2-3 km near coasts
        double coast = c * 25000;
        s.coast = coast;

        double spawn = smooth(1200, 3200, Math.sqrt(x * x + z * z)); // no mountains right round the spawn forest

        // mountain chains: long bands where a warped noise crosses zero, only where a second, larger noise allows them
        double cx = x + 2200 * chainWarpX.fbm(x, z, 1 / 10000.0, 2);
        double cz = z + 2200 * chainWarpZ.fbm(x, z, 1 / 10000.0, 2);
        double ridge = 1 - Math.abs(chainNoise.fbm(cx, cz, 1 / 14000.0, 2));
        double mask = smooth(-0.15, 0.3, chainMask.fbm(x, z, 1 / 24000.0, 2));
        double pass = 0.6 + 0.4 * smooth(-0.4, 0.2, chainPass.fbm(x, z, 1 / 4500.0, 2));
        double land = smooth(-1500, 600, coast);
        double band = smooth(0.66, 0.96, ridge);
        // tent profile: highest on the chain's centre line, falling off to both sides
        double tent = Math.max(0, Math.min(1, (ridge - 0.66) / 0.34));
        double core = band * mask * land * spawn;
        s.mountain = core;
        // lowland
        double base;
        if (c >= 0) base = SEA + 1 + 3 * smooth(0, 0.012, c) + 28 * smooth(0.01, 0.35, c);
        else base = SEA + 1 - 4 * smooth(0, -0.01, c) - 34 * smooth(-0.005, -0.12, c);
        double h = smooth(-0.15, 0.55, hills.fbm(x, z, 1 / 5500.0, 3));
        s.hills = h;
        double inland = smooth(0, 700, coast);
        double hillAmp = (3 + 38 * h) * (0.12 + 0.88 * inland); // flat by the sea, so shores get beaches
        double detail = coarse ? 0 : hillDetail.fbm(x, z, 1 / 750.0, 5);
        double lowland = hillAmp * (detail + 0.15);
        double pl = plateau.fbm(x, z, 1 / 7000.0, 4);
        double plateauRise = 34 * smooth(0.40, 0.44, pl) + 22 * smooth(0.55, 0.58, pl);
        lowland += plateauRise * smooth(800, 2500, coast) * (1 - h * 0.5);

        // the crest along the centre line, and spurs (ridged multifractal) running off it with valleys between,
        // so erosion has real valleys to deepen
        double rugged = coarse ? 0.3 : peaks.ridged(x, z, 1 / 1900.0, 6);
        double crest = Math.pow(tent, 1.6);
        double mountainH = mask * land * spawn * pass * (25 * band + 150 * crest + 120 * rugged * Math.sqrt(tent) - 30 * tent);
        double height = base + lowland * (1 - core) + mountainH;
        if (height > SOFT_TOP) height = SOFT_TOP + TOP_ROOM * Math.tanh((height - SOFT_TOP) / TOP_ROOM);
        s.height = height;
        if (coarse) return;

        s.temperature = 0.08 + 1.9 * temperature.fbm(x, z, 1 / TEMPERATURE_SIZE, 4) + 0.12 * variation.fbm(x, z, 1 / 600.0, 3);
        s.humidity = 1.6 * humidity.fbm(x + 777, z, 1 / HUMIDITY_SIZE, 4) + 0.12 * variation.fbm(x - 5000, z, 1 / 500.0, 3);
    }

    /**
     * Rain shadow and windward rain (plan section 4): looks upwind for ground well above this spot. Behind a chain the
     * air has rained out (negative, down to -0.55); where the ground climbs ahead into the wind it rains more (up to
     * +0.15). The wind turns slowly across the world.
     */
    double rain(double x, double z, double here) {
        double angle = Math.PI * 2 * wind.fbm(x, z, 1 / 60000.0, 2);
        double dx = Math.cos(angle), dz = Math.sin(angle);
        Sample s = new Sample();
        double shadow = 0, lift = 0;
        for (double d : new double[] {500, 1100, 1900, 3000}) {
            sample(x - dx * d, z - dz * d, s);
            shadow = Math.max(shadow, (s.height - Math.max(here, SEA) - 30) / 140 * (1 - d / 4200));
        }
        sample(x + dx * 600, z + dz * 600, s);
        lift = (s.height - Math.max(here, SEA)) / 120;
        return -0.55 * Math.max(0, Math.min(1, shadow)) + 0.15 * Math.max(0, Math.min(1, lift));
    }

    /** The sign of vanilla's weirdness (it picks the variant biomes) in patches of a few kilometres. */
    double weirdSign(double x, double z) {
        return variation.fbm(x + 91300, z, 1 / VARIANT_SIZE, 3) >= 0 ? 1 : -1;
    }

    /** Noise about -1..1 over a kilometre or so, for wandering edges. */
    double edgeNoise(double x, double z) {
        return variation.fbm(x - 40000, z + 12000, 1 / 1400.0, 3) * 1.6;
    }

    static double smooth(double a, double b, double v) {
        double t = Math.max(0, Math.min(1, (v - a) / (b - a)));
        return t * t * (3 - 2 * t);
    }
}
