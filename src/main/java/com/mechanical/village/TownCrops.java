package com.mechanical.village;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

import com.mechanical.Farming;
import com.mechanical.Flora;
import com.mechanical.capital.CapitalParade;

import net.minecraft.world.level.block.state.BlockState;

/**
 * What a town land grows, chosen once from its seed and its climate: three to five field crops, the gardens' vegetables and
 * herbs, berry bushes and the orchard's fruit or nut trees. Crops go by the game's own growth windows ({@link Farming#climate}),
 * bushes by the thickets' own ({@code ThicketBushBlock.suits}); herbs, the old berry bushes and the fruit trees by the base
 * temperatures of their home biomes (scripts/gen_herbs.py, gen_flora.py BUSH_CLIMATE, fruit_homes.py).
 */
final class TownCrops {
    /** A plant: its block id ("%d" for its age where it has one), its oldest age, or 0 and the base temperatures it grows in. */
    record Plant(String id, int age, float lo, float hi) {
        Plant(String id, int age) {
            this(id, age, 0, 0);
        }

        /** Its block at growth g (0..1). */
        String at(double g) {
            return age == 0 ? id : String.format(id, Math.min(age, (int) Math.round(g * age)));
        }
    }

    private static final List<Plant> FIELD = List.of(new Plant("wheat[age=%d]", 7), new Plant("carrots[age=%d]", 7), new Plant("potatoes[age=%d]", 7),
            new Plant("beetroots[age=%d]", 3), new Plant("mechanical:barley_crop[age=%d]", 7), new Plant("mechanical:einkorn_crop[age=%d]", 7),
            new Plant("mechanical:emmer_crop[age=%d]", 7), new Plant("mechanical:oat_crop[age=%d]", 7), new Plant("mechanical:pea_crop[age=%d]", 7),
            new Plant("mechanical:flax_crop[age=%d]", 7), new Plant("mechanical:maize_crop[age=%d,half=lower]", 7), new Plant("melon_stem[age=%d]", 7),
            new Plant("pumpkin_stem[age=%d]", 7), new Plant("mechanical:broad_bean_crop[age=%d]", 7), new Plant("mechanical:rapeseed_crop[age=%d]", 7),
            new Plant("mechanical:turnip_crop[age=%d]", 7), new Plant("mechanical:cabbage_crop[age=%d]", 7), new Plant("mechanical:mustard_crop[age=%d]", 7));
    private static final List<Plant> GARDEN = List.of(new Plant("mechanical:garlic_crop[age=%d]", 7), new Plant("mechanical:onion_crop[age=%d]", 7),
            new Plant("mechanical:cabbage_crop[age=%d]", 7), new Plant("mechanical:leek_crop[age=%d]", 7), new Plant("mechanical:parsnip_crop[age=%d]", 7),
            new Plant("mechanical:celery_crop[age=%d]", 7), new Plant("mechanical:turnip_crop[age=%d]", 7), new Plant("mechanical:lettuce_crop[age=%d]", 7),
            new Plant("mechanical:dill_crop[age=%d]", 7), new Plant("mechanical:saffron_crop[age=%d]", 7), new Plant("mechanical:ginger_crop[age=%d]", 7),
            new Plant("carrots[age=%d]", 7), new Plant("beetroots[age=%d]", 3), new Plant("mechanical:pea_crop[age=%d]", 7),
            new Plant("mechanical:broad_bean_crop[age=%d]", 7));
    // shortcut: herbs, the old bushes and the fruit trees have no climate window in code, only home biomes; these are those biomes' base temperatures. Upgrade if they get one.
    private static final List<Plant> HERBS = List.of(new Plant("mechanical:wild_thyme", 0, 0.2F, 1.2F), new Plant("mechanical:wild_marjoram", 0, 0.6F, 1.2F),
            new Plant("mechanical:yarrow", 0, 0.3F, 0.9F), new Plant("mechanical:chamomile", 0, 0.6F, 1.0F), new Plant("mechanical:sorrel", 0, 0.4F, 0.9F),
            new Plant("mechanical:sage", 0, 0.6F, 2.0F), new Plant("mechanical:rosemary", 0, 1.2F, 2.0F), new Plant("mechanical:hops", 0, 0.7F, 0.8F));
    private static final List<Plant> BUSHES = List.of(new Plant("mechanical:raspberry_bush", 0, 0.5F, 0.8F), new Plant("mechanical:blueberry_bush", 0, 0.2F, 0.7F),
            new Plant("mechanical:lingonberry_bush", 0, -0.5F, 0.4F), new Plant("mechanical:wild_strawberry_bush", 0, 0.5F, 0.9F),
            new Plant("mechanical:elderberry_bush", 0, 0.5F, 0.9F), new Plant("mechanical:blackberry_bush", 0, 0.2F, 0.9F));
    /** Fruit and nut trees: the wood the trunk is of. Warm-only ones (Trees.WARM_ONLY) start at 1.0, above Trees.CITRUS_MIN_TEMPERATURE. */
    private static final List<Plant> TREES = List.of(new Plant("apple", 0, 0.4F, 0.9F), new Plant("pear", 0, 0.6F, 0.9F), new Plant("plum", 0, 0.4F, 0.95F),
            new Plant("damson", 0, 0.4F, 0.9F), new Plant("sweet_cherry", 0, 0.5F, 0.9F), new Plant("sour_cherry", 0, 0.3F, 0.9F), new Plant("walnut", 0, 0.6F, 0.95F),
            new Plant("chestnut", 0, 0.65F, 0.95F), new Plant("quince", 0, 0.65F, 0.95F), new Plant("medlar", 0, 0.6F, 0.9F), new Plant("mulberry", 0, 0.6F, 0.95F),
            new Plant("rowan", 0, 0.2F, 0.65F), new Plant("bird_cherry", 0, 0.3F, 0.8F), new Plant("cornelian_cherry", 0, 0.55F, 0.9F),
            new Plant("almond", 0, 0.6F, 2.0F), new Plant("apricot", 0, 0.6F, 2.0F), new Plant("peach", 0, 1.0F, 2.0F), new Plant("olive", 0, 1.0F, 2.0F),
            new Plant("fig", 0, 1.0F, 2.0F), new Plant("lemon", 0, 1.0F, 2.0F), new Plant("carob", 0, 1.0F, 2.0F), new Plant("bitter_orange", 0, 1.0F, 2.0F),
            new Plant("clementine", 0, 1.0F, 2.0F), new Plant("persimmon", 0, 1.0F, 2.0F), new Plant("pomegranate", 0, 1.2F, 2.0F),
            new Plant("pistachio", 0, 1.2F, 2.0F), new Plant("date_palm", 0, 1.5F, 2.0F));

    /** The biome base temperature (vanilla's scale) its land is like, and its air by day out of season (Temperature.ambient's scale). */
    final float base, temp;
    private final Medieval.Style style;
    final List<Plant> fields, garden, herbs, bushes, trees;

    TownCrops(long seed, Medieval.Style style, float warmth) {
        this.style = style;
        base = base(style, warmth);
        temp = 6 + base * 8; // Temperature.ambient without season, night, rain or height
        Random r = new Random(seed ^ 0x43524F5053L);
        List<Plant> f = new ArrayList<>(pick(FIELD.stream().filter(TownCrops::grain).toList(), 1 + r.nextInt(2), r)); // bread first: one or two grains, then the rest
        f.addAll(pick(FIELD.stream().filter(p -> !grain(p)).toList(), 3 + r.nextInt(3) - f.size(), r));
        fields = List.copyOf(f);
        garden = pick(GARDEN, 4 + r.nextInt(3), r);
        herbs = pick(HERBS, 1 + r.nextInt(2), r);
        List<Plant> bush = new ArrayList<>(BUSHES);
        Flora.THICKETS.forEach((name, b) -> { // the thickets' own window; none that poison
            if (b.get().suits(base) && !b.get().defaultBlockState().is(Flora.POISONOUS_BUSHES)) bush.add(new Plant("mechanical:" + name, 0, base, base));
        });
        bushes = pick(bush, 2 + r.nextInt(2), r);
        trees = pick(TREES.stream().filter(p -> !p.id.equals("date_palm") || style == Medieval.Style.DESERT).toList(), 2 + r.nextInt(2), r);
    }

    private static boolean grain(Plant p) {
        return p.id.startsWith("wheat") || p.id.contains("barley") || p.id.contains("einkorn") || p.id.contains("emmer") || p.id.contains("oat_") || p.id.contains("maize");
    }

    TownCrops(TownLand t) {
        this(t.site.seed(), t.style, t.site.warmth());
    }

    /**
     * A temperate land's warmth as the biome base temperature vanilla's bands give there: taiga and birch 0.25-0.6 in the
     * cool band, plains and forest 0.7-0.8 in the mild, up to the warm forests' 0.95; the hot lands' (savanna, desert) 2.0.
     */
    static float base(Medieval.Style style, float warmth) {
        if (style != Medieval.Style.TEMPERATE) return 2.0F;
        float t = Math.clamp(warmth, -0.45F, 0.55F);
        if (t < -0.15F) return 0.25F + 0.35F * (t + 0.45F) / 0.3F;
        if (t < 0.2F) return 0.7F + 0.1F * (t + 0.15F) / 0.35F;
        return 0.8F + 0.15F * (t - 0.2F) / 0.35F;
    }

    /** How well a plant does here, 0 (it would not grow) to 1 (its best). */
    float fit(Plant p) {
        if (p.age == 0) return base >= p.lo && base <= p.hi ? 1 : 0;
        Farming.Climate c = Farming.climate(TownGround.state(p.at(0)).getBlock());
        if (c == null || temp <= c.min() || temp >= c.max()) return 0;
        return temp < c.bestLo() ? (temp - c.min()) / (c.bestLo() - c.min()) : temp > c.bestHi() ? (c.max() - temp) / (c.max() - c.bestHi()) : 1;
    }

    /** Up to n of them that grow here, in a seeded order: those at or near their best first, then the rest by how well. */
    private List<Plant> pick(List<Plant> from, int n, Random r) {
        List<Plant> all = new ArrayList<>(from);
        java.util.Collections.shuffle(all, r);
        all.removeIf(p -> fit(p) <= 0);
        all.sort(Comparator.comparingDouble((Plant p) -> fit(p) >= 0.75 ? 1 : fit(p)).reversed()); // stable: the good ones keep their shuffled order
        return List.copyOf(all.subList(0, Math.clamp(n, 0, all.size())));
    }

    /** A field strip's crop at growth g (0..1) on farmland at y s: maize grows a top from age 4, a melon or pumpkin patch has its fruit lying here and there. */
    void field(int strip, double g, double n, int s, TownGround.Put put) {
        Plant p = fields.get(Math.floorMod(strip, fields.size()));
        put.at(s, TownGround.state("farmland[moisture=7]"));
        String fruit = p.id.startsWith("melon") ? "melon" : p.id.startsWith("pumpkin") && style != Medieval.Style.DESERT ? "pumpkin" : null; // the desert's pumpkin is a pot (TownStyle)
        if (fruit != null && n < 0.12) {
            put.at(s + 1, TownGround.state(fruit));
            return;
        }
        String at = p.at(g);
        put.at(s + 1, TownGround.state(at));
        if (at.contains("half=lower") && Math.round(g * 7) >= 4) put.at(s + 2, TownGround.state(at.replace("half=lower", "half=upper")));
    }

    /** A garden bed's plant: a vegetable at growth g, or every third bed a herb. */
    BlockState bed(int which, double g) {
        if (Math.floorMod(which, 3) == 2 && !herbs.isEmpty()) return TownGround.state(herbs.get(Math.floorMod(which / 3, herbs.size())).id);
        return TownGround.state(garden.get(Math.floorMod(which, garden.size())).at(g));
    }

    /** A garden's berry bush, the same kind all over one garden. */
    BlockState bush(int garden) {
        return TownGround.state(bushes.get(Math.floorMod(garden, bushes.size())).id + "[age=2]");
    }

    /** An orchard tree on the ground block at y: a small round-crowned fruit tree of a kind the land grows, its fruit coming here and there. */
    void tree(CapitalParade.Put put, int x, int y, int z, long seed) {
        Random r = new Random(seed);
        String kind = trees.get(r.nextInt(trees.size())).id;
        if (kind.equals("date_palm")) {
            TownStyle.palm(put, x, y, z, seed);
            return;
        }
        BlockState log = TownGround.state("mechanical:" + (kind.equals("apple") ? "wild_apple" : kind) + "_log[axis=y]");
        String leaves = "mechanical:" + kind + "_leaves[persistent=true,age=";
        int trunk = 2 + r.nextInt(2), top = y + trunk;
        for (int yy = y + 1; yy <= top + 1; yy++) put.at(x, yy, z, log);
        double rx = 2.2 + r.nextDouble() * 0.6, ry = 1.7 + r.nextDouble() * 0.4, cy = top + 2;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int yy = top; yy <= top + 4; yy++) {
                    double e = (dx * dx + dz * dz) / (rx * rx) + (yy - cy) * (yy - cy) / (ry * ry);
                    if (e > 1 || e > 0.7 && r.nextInt(3) == 0 || dx == 0 && dz == 0 && yy <= top + 1) continue;
                    put.at(x + dx, yy, z + dz, TownGround.state(leaves + (r.nextInt(4) == 0 ? 2 : 0) + "]"));
                }
    }
}
