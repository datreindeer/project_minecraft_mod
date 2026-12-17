package com.mechanical.magic;

import static com.mechanical.magic.Element.*;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.RoughLogItem;
import com.mechanical.people.MagicGoods;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What a staff's parts give (docs/staff-crafting-plan.md, "Stats", "Träslag", "Gems"). Pure: the numbers come from the
 * {@link Parts} and the wielder's MAGIC level every time, never from the stack, so the tables can be rebalanced.
 * <pre>
 * wood  = mean(log1, log2)
 * magic = (wood + gem) x dust x craftsmanship        (novice 0.5 + level x 0.002, arcane 0.8 + level x 0.002; level = crafter's)
 * dur   = wood.durability x dust x durability craft  (novice 0.65 + level x 0.002, arcane 0.9 + level x 0.002)
 * </pre>
 */
public final class StaffStats {
    /** One rough log's share: magic power, max mana, mana regen per second, cooldown reduction (%), durability, affinities (%). */
    public record Wood(double power, double mana, double regen, double cooldown, int durability, Map<Element, Double> affinity) {}

    /** Where a gem moves a quarter of its stats (power, mana) or what it adds instead (regen +0.1 per tier). */
    public enum Lean { NONE, POWER, MANA, REGEN }

    /** A cut gem: rarity tier 1-4, its element, a flawless one's second element (null: none), its lean, cooldown reduction (%). */
    public record Gem(int tier, Element element, @Nullable Element second, Lean lean, double cooldown, boolean magic) {}

    /**
     * What a staff was made of: two rough logs, a cut or flawless gem, a dust, the bench ("novice" or "arcane"), the crafter's
     * MAGIC level, a seed drawn at crafting (a Flawless Opal's second element) and the element a rune gave the gem (null: its own).
     */
    public record Parts(Item log1, Item log2, Item gem, Item dust, String bench, int crafterLevel, int seed, @Nullable Element attunement) {
        public Parts(Item log1, Item log2, Item gem, Item dust, String bench, int crafterLevel, int seed) {
            this(log1, log2, gem, dust, bench, crafterLevel, seed, null);
        }

        public boolean arcane() {
            return ARCANE_BENCH.equals(bench);
        }
    }

    /**
     * A staff in a wielder's hand: magic power, max mana, mana regen per second, cooldown reduction % (at most 50), durability,
     * the element affinities % that count, those that don't yet (element -> MAGIC level it needs) and the MAGIC level that
     * would give more of a flawless gem (0: nothing more to give).
     */
    public record Stats(double power, double maxMana, double regen, double cooldown, int durability, Map<Element, Double> affinities,
            Map<Element, Integer> locked, int flawlessNeeds) {}

    /** The staff's element: the one its gem is attuned to, else the gem's primary one, a magic gem's or Wizard stone's own. Its base spell follows it. */
    public static Element element(Parts parts) {
        if (parts.attunement() != null) return parts.attunement();
        Gem g = row(parts.gem());
        return g != null ? g.element() : ARCANE;
    }

    /**
     * The key of a staff stone's look (scripts/gen_staff_look.py draws one per key): the gem's table name, "flawless_" before
     * it for a flawless one, a Flawless Opal with its drawn second element after it, a magic gem's or Wizard stone's id path;
     * "none" for anything else.
     */
    public static String stoneKey(Item gem, int seed) {
        String name = gemName(gem);
        if (name == null) return "none";
        if (MAGIC_GEMS.containsKey(name)) return BuiltInRegistries.ITEM.getKey(gem).getPath();
        if (!flawless(gem)) return name;
        return "flawless_" + name + ("opal".equals(name) ? "_" + second(gem, seed).key() : "");
    }

    public static final String NOVICE_BENCH = "novice", ARCANE_BENCH = "arcane";
    public static final double MAX_COOLDOWN = 50;
    /** Flawless gems: second element at half strength from this MAGIC level, everything from FULL. */
    public static final int FLAWLESS_PARTIAL = 25, FLAWLESS_FULL = 50;

    private static final double[] TIER_POWER = {2, 3, 5, 7}, TIER_MANA = {10, 20, 30, 40}, TIER_AFFINITY = {10, 15, 20, 25};
    private static final Map<String, Wood> WOODS = new HashMap<>();
    private static final Map<String, Gem> GEMS = new HashMap<>();
    /** The magic gems and Wizard stones: tier 4 strength x1.25, only the Castle Arcane benches take them. */
    private static final Map<String, Gem> MAGIC_GEMS = new HashMap<>();
    public static final double MAGIC_GEM_BOOST = 1.25;
    /** Vanilla items that are cut gems here. */
    private static final Map<String, String> VANILLA_GEMS = Map.of("diamond", "diamond", "emerald", "emerald", "amethyst_shard", "amethyst");
    /** A Flawless Opal's second element is drawn from these. */
    private static final List<Element> OPAL_SECONDS = List.of(FIRE, WATER, ICE, EARTH, WIND, LIGHTNING, NATURE, LIGHT, SHADOW, DEATH, BLOOD);

    private static void wood(String name, double power, double mana, double regen, int durability, Object... affinity) {
        quickWood(name, power, mana, regen, 0, durability, affinity);
    }

    private static void quickWood(String name, double power, double mana, double regen, double cooldown, int durability, Object... affinity) {
        Map<Element, Double> map = new EnumMap<>(Element.class);
        for (int i = 0; i < affinity.length; i += 2) map.put((Element) affinity[i], ((Number) affinity[i + 1]).doubleValue());
        WOODS.put(name, new Wood(power, mana, regen, cooldown, durability, map));
    }

    private static void gem(String name, int tier, Element element, @Nullable Element second, Lean lean) {
        GEMS.put(name, new Gem(tier, element, second, lean, element == WIND || element == LIGHTNING ? 5 * tier : 0, false));
    }

    private static void magic(String name, Element element, Element second) {
        MAGIC_GEMS.put(name, new Gem(4, element, second, Lean.NONE, 0, true));
    }

    static {
        wood("moonwood", 6, 60, 1.0, 350, MOON, 15, ARCANE, 10);
        wood("yew", 4, 20, 0.3, 450, DEATH, 15);
        wood("rowan", 3, 30, 0.5, 380, LIGHT, 15);
        quickWood("ash", 3, 25, 0.4, 5, 420, LIGHTNING, 10, WIND, 10);
        wood("dark_oak", 3, 15, 0.2, 460, SHADOW, 15);
        wood("pale_oak", 3, 20, 0.2, 320, DEATH, 10, SHADOW, 5);
        wood("walnut", 3, 15, 0.1, 420);
        wood("hazel", 2, 40, 0.6, 300, ARCANE, 10);
        wood("willow", 2, 30, 0.5, 250, WATER, 15);
        wood("oak", 2, 15, 0.2, 480, EARTH, 15);
        wood("pomegranate", 2, 10, 0.2, 260, BLOOD, 15);
        wood("alder", 1, 20, 0.3, 300, BLOOD, 10, WATER, 5);
        wood("linden", 1, 25, 0.7, 280, NATURE, 10);
        wood("wild_apple", 1, 25, 0.4, 260, NATURE, 5, LIGHT, 5);
        wood("olive", 1, 20, 0.4, 400, LIGHT, 10);
        wood("birch", 1, 15, 0.3, 240, LIGHT, 10);
        // light, quick woods: Aspen, Poplar, Cherry and Ash shorten cooldowns ("Cooldown-statens källor")
        quickWood("aspen", 1, 15, 0.3, 10, 220, WIND, 15);
        quickWood("poplar", 1, 10, 0.2, 8, 240, WIND, 10);
        quickWood("cherry", 1, 20, 0.3, 5, 260, WIND, 10);
        wood("pine", 1, 15, 0.2, 300, ICE, 10);
        wood("spruce", 1, 15, 0.2, 340, ICE, 15);
        wood("acacia", 1, 10, 0.2, 360, FIRE, 15);
        wood("date_palm", 1, 10, 0.3, 260, FIRE, 10, WIND, 5);
        wood("jungle", 1, 15, 0.3, 320, NATURE, 15);
        wood("mangrove", 1, 15, 0.3, 340, WATER, 10, NATURE, 5);
        wood("beech", 0, 10, 0.1, 450);
        wood("chestnut", 0, 5, 0.1, 460, EARTH, 5);
        // the orchard: almost only durability
        Map.ofEntries(Map.entry("almond", 220), Map.entry("apricot", 220), Map.entry("bird_cherry", 240), Map.entry("bitter_orange", 200),
                Map.entry("clementine", 200), Map.entry("lemon", 200), Map.entry("medlar", 260), Map.entry("mulberry", 260), Map.entry("peach", 220),
                Map.entry("pear", 260), Map.entry("plum", 240), Map.entry("quince", 280), Map.entry("sweet_cherry", 240),
                Map.entry("fig", 200), Map.entry("sour_cherry", 240), Map.entry("persimmon", 320), Map.entry("damson", 240), Map.entry("mango", 260),
                Map.entry("pistachio", 280), Map.entry("avocado", 200), Map.entry("lime", 200), Map.entry("carob", 320), Map.entry("cornelian_cherry", 340),
                Map.entry("pawpaw", 180))
                .forEach((name, durability) -> wood(name, 0, 5, 0.1, durability));

        gem("garnet", 1, FIRE, BLOOD, Lean.NONE);
        gem("carnelian", 1, FIRE, EARTH, Lean.NONE);
        gem("agate", 1, EARTH, NATURE, Lean.NONE);
        gem("jasper", 1, EARTH, FIRE, Lean.NONE);
        gem("amber", 1, NATURE, FIRE, Lean.NONE);
        gem("chalcedony", 1, ICE, WATER, Lean.NONE);
        gem("clear_quartz", 1, ARCANE, null, Lean.MANA); // flawless: +50% Max Mana instead of a second element
        gem("topaz", 2, LIGHTNING, FIRE, Lean.POWER);
        gem("jade", 2, NATURE, EARTH, Lean.REGEN);
        gem("opal", 2, ARCANE, null, Lean.NONE); // flawless: a second element drawn at crafting (Parts.seed)
        gem("turquoise", 2, WIND, WATER, Lean.NONE);
        gem("rose_quartz", 2, LIGHT, WATER, Lean.REGEN);
        gem("citrine", 2, LIGHT, FIRE, Lean.NONE);
        gem("smoky_quartz", 2, DEATH, EARTH, Lean.NONE);
        gem("aquamarine", 2, WATER, WIND, Lean.MANA);
        gem("celestine", 2, WIND, LIGHT, Lean.NONE);
        gem("amethyst", 2, ARCANE, LIGHT, Lean.MANA);
        gem("sapphire", 3, WATER, ICE, Lean.MANA);
        gem("peridot", 3, NATURE, LIGHT, Lean.REGEN);
        gem("fluorite", 3, ARCANE, LIGHTNING, Lean.NONE);
        gem("tourmaline", 3, LIGHTNING, EARTH, Lean.NONE);
        gem("bloodstone", 3, BLOOD, EARTH, Lean.POWER);
        gem("emerald", 3, NATURE, WATER, Lean.REGEN);
        gem("ruby", 4, FIRE, BLOOD, Lean.POWER);
        gem("diamond", 4, LIGHT, LIGHTNING, Lean.POWER);
        gem("moonstone", 4, ICE, ARCANE, Lean.REGEN); // its double regen at night: Staffs.init

        magic("bleedstone", RIFT, BLOOD);
        magic("duskglass", SHADOW, RIFT);
        magic("grave_onyx", SOUL, DEATH);
        magic("eyestone", MIND, ARCANE);
        magic("seers_eye", MIND, ARCANE);
        magic("emberheart", EMBER, FIRE);
        magic("dawnstone", DAWN, LIGHT);
        magic("nightglass", MOON, SHADOW);
        magic("starfall_shard", CELESTIAL, LIGHT);
        magic("phantom_eye", WIND, SHADOW);
    }

    /** The wood a rough log is of, if it has a row (all 40 do). */
    public static @Nullable Wood wood(Item item) {
        return item instanceof RoughLogItem log ? WOODS.get(log.wood()) : null;
    }

    /** The table row of a cut or flawless gem of tier 1-4 (magic gems and the Wizards' stones: null, for the Arcane bench later). */
    public static @Nullable Gem gem(Item item) {
        String name = gemName(item);
        return name == null ? null : GEMS.get(name);
    }

    /** The table row of a cut or flawless gem, a magic gem or a Wizard stone (the Arcane Staff Bench takes all of these). */
    public static @Nullable Gem row(Item item) {
        String name = gemName(item);
        return name == null ? null : GEMS.containsKey(name) ? GEMS.get(name) : MAGIC_GEMS.get(name);
    }

    public static boolean flawless(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id.getPath().startsWith("flawless_") && row(item) != null;
    }

    /** The flawless version of a cut gem (a magic gem too, if it has one), or null. */
    public static @Nullable Item flawlessOf(Item gem) {
        String name = gemName(gem);
        if (name == null || flawless(gem)) return null;
        Item out = BuiltInRegistries.ITEM.getOptional(Identifier.fromNamespaceAndPath(Mechanical.MODID, "flawless_" + name)).orElse(null);
        return out == null || out == net.minecraft.world.item.Items.AIR ? null : out;
    }

    static @Nullable String gemName(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        if (id.getNamespace().equals("minecraft")) return VANILLA_GEMS.get(id.getPath());
        if (!id.getNamespace().equals(Mechanical.MODID)) return null;
        String path = id.getPath().startsWith("flawless_") ? id.getPath().substring("flawless_".length()) : id.getPath();
        return GEMS.containsKey(path) || MAGIC_GEMS.containsKey(path) ? path : null;
    }

    /** Primary element of a magic gem or Wizard stone (only the Castle Arcane benches take them), or null. */
    public static @Nullable Element magicGem(Item item) {
        Gem g = row(item);
        return g != null && g.magic() ? g.element() : null;
    }

    /** Arcane Dust x0.8, Superior Arcane Dust x1.2; 0 for anything else. */
    public static double dust(Item item) {
        return item == MagicGoods.ARCANE_DUST.get() ? 0.8 : item == MagicGoods.SUPERIOR_ARCANE_DUST.get() ? 1.2 : 0;
    }

    /** Whether a bench takes this item as a staff gem: the Arcane one also takes magic gems and Wizard stones. */
    public static boolean takesGem(boolean arcane, Item gem) {
        return arcane ? row(gem) != null : gem(gem) != null;
    }

    /** Whether these four items make a staff at that bench. */
    public static boolean fits(boolean arcane, Item log1, Item log2, Item gem, Item dust) {
        return wood(log1) != null && wood(log2) != null && takesGem(arcane, gem) && dust(dust) > 0;
    }

    /** Multiplier on the magic stats for a staff made at this bench by a crafter of this MAGIC level. */
    public static double craftsmanship(String bench, int crafterLevel) {
        return (ARCANE_BENCH.equals(bench) ? 0.8 : 0.5) + crafterLevel * 0.002;
    }

    /** Multiplier on durability for a staff made at this bench by a crafter of this MAGIC level. */
    public static double durabilityCraft(String bench, int crafterLevel) {
        return (ARCANE_BENCH.equals(bench) ? 0.9 : 0.65) + crafterLevel * 0.002;
    }

    /** The second element a flawless gem gives (an Opal's drawn from the seed); null for Clear Quartz. */
    public static @Nullable Element second(Item gem, int seed) {
        Gem g = row(gem);
        if (g == null) return null;
        return "opal".equals(gemName(gem)) ? OPAL_SECONDS.get(Math.floorMod(seed, OPAL_SECONDS.size())) : g.second();
    }

    /** A cut gem's own share before dust and bench: magic power, max mana, regen, primary affinity (its lean applied). */
    public static double[] base(Gem g) {
        int t = g.tier() - 1;
        double gp = TIER_POWER[t], gm = TIER_MANA[t], gr = 0;
        switch (g.lean()) {
            case POWER -> { gp *= 1.25; gm *= 0.75; }
            case MANA -> { gp *= 0.75; gm *= 1.25; }
            case REGEN -> { gp *= 0.75; gm *= 0.75; gr = 0.1 * g.tier(); }
            case NONE -> {}
        }
        double boost = g.magic() ? MAGIC_GEM_BOOST : 1;
        return new double[] {gp * boost, gm * boost, gr, TIER_AFFINITY[t] * boost};
    }

    /** Whether the gem is a Clear Quartz or Opal (their flawless extra isn't a fixed second element). */
    public static @Nullable String special(Item gem) {
        String name = gemName(gem);
        return "clear_quartz".equals(name) || "opal".equals(name) ? name : null;
    }

    /** What the staff does in the hand of a wielder of this MAGIC level. */
    public static Stats of(Parts parts, int wielderLevel) {
        Wood a = WOODS.getOrDefault(woodName(parts.log1()), WOODS.get("oak")), b = WOODS.getOrDefault(woodName(parts.log2()), WOODS.get("oak"));
        double power = (a.power() + b.power()) / 2, mana = (a.mana() + b.mana()) / 2, regen = (a.regen() + b.regen()) / 2;
        double cooldown = (a.cooldown() + b.cooldown()) / 2, durability = (a.durability() + b.durability()) / 2.0;
        Map<Element, Double> affinity = new EnumMap<>(Element.class);
        a.affinity().forEach((e, v) -> affinity.merge(e, v / 2, Double::sum));
        b.affinity().forEach((e, v) -> affinity.merge(e, v / 2, Double::sum));
        Map<Element, Integer> locked = new EnumMap<>(Element.class);
        int flawlessNeeds = 0;

        Gem g = row(parts.gem());
        if (g != null) {
            int t = g.tier() - 1;
            double[] base = base(g);
            double gp = base[0], gm = base[1], gr = base[2], ga = base[3];
            double gc = g.cooldown();
            if (flawless(parts.gem())) {
                // the wielder's level decides how much of a flawless gem works: 0-24 none, 25-49 level/50, 50+ all
                double share = wielderLevel < FLAWLESS_PARTIAL ? 0 : wielderLevel < FLAWLESS_FULL ? wielderLevel / 50.0 : 1;
                double strength = wielderLevel < FLAWLESS_PARTIAL ? 0 : wielderLevel < FLAWLESS_FULL ? 0.5 : 1;
                double mult = 1 + 0.5 * share;
                double baseMana = gm;
                gp *= mult; gm *= mult; gr *= mult; ga *= mult; gc *= mult;
                Element second = second(parts.gem(), parts.seed());
                if (second == null) gm += baseMana * 0.5 * share; // Clear Quartz: +50% Max Mana instead
                else if (strength == 0) locked.put(second, FLAWLESS_PARTIAL);
                else affinity.merge(second, TIER_AFFINITY[t] / 2 * strength * (g.magic() ? MAGIC_GEM_BOOST : 1), Double::sum);
                if (share < 1) flawlessNeeds = wielderLevel < FLAWLESS_PARTIAL ? FLAWLESS_PARTIAL : FLAWLESS_FULL;
            }
            power += gp;
            mana += gm;
            regen += gr;
            cooldown += gc;
            affinity.merge(element(parts), ga, Double::sum);
        }
        for (var it = affinity.entrySet().iterator(); it.hasNext(); ) {
            var e = it.next();
            if (e.getKey().highEnd() && wielderLevel < Element.HIGH_END_LEVEL) {
                locked.put(e.getKey(), Element.HIGH_END_LEVEL);
                it.remove();
            }
        }

        double dust = dust(parts.dust());
        double m = dust * craftsmanship(parts.bench(), parts.crafterLevel());
        affinity.replaceAll((e, v) -> v * m);
        return new Stats(power * m, mana * m, regen * m, Math.min(MAX_COOLDOWN, cooldown * m),
                (int) Math.round(durability * dust * durabilityCraft(parts.bench(), parts.crafterLevel())), affinity, locked, flawlessNeeds);
    }

    private static String woodName(Item item) {
        return item instanceof RoughLogItem log ? log.wood() : "";
    }

    /** Every wood has a row (the self-check the gametest runs). */
    public static boolean everyWood() {
        return WOODS.keySet().containsAll(Mechanical.WOODS) && WOODS.size() == Mechanical.WOODS.size();
    }

    /** The staff a player holds (main hand first), or null. */
    public static @Nullable ItemStack heldStaff(Player player) {
        for (InteractionHand hand : InteractionHand.values()) {
            ItemStack stack = player.getItemInHand(hand);
            if (stack.has(Staffs.STAFF_PARTS.get())) return stack;
        }
        return null;
    }

    /** What the staff the player holds gives them now (their MAGIC level counted), or null without a staff. For the mana and spell systems. */
    public static @Nullable Stats held(Player player) {
        ItemStack staff = heldStaff(player);
        return staff == null ? null : of(staff.get(Staffs.STAFF_PARTS.get()), Skills.level(player, Skill.MAGIC));
    }

    private StaffStats() {}
}
