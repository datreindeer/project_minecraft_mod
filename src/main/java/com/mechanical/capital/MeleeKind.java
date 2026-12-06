package com.mechanical.capital;

/**
 * The Melee Guild's people (docs/capital-plan.md, "Melee Guild"). {@code id} names the skins
 * (textures/entity/capital/melee/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png) and the dialog lines (entity.mechanical.capital_fighter.&lt;id&gt;.line.a / .b).
 * The order of the kinds and of the acts is the generator's (scripts/gen_capital_melee.py asserts both).
 */
public enum MeleeKind {
    GUILDMASTER("guildmaster"), INSTRUCTOR("instructor"), DUELIST("duelist"), SHIELD_VETERAN("shield_veteran"), TWO_HANDER("two_hander"), AXE_FIGHTER("axe_fighter"), DRILLMASTER("drillmaster"), BRAWLER("brawler"), RECRUIT("recruit"), ARMOURER("armourer"), QUARTERMASTER("quartermaster"), SURGEON("surgeon");

    /** What one does at work: its own thing, one side of a sparring pair, the straw man, the line's drill, the sandbag, binding an arm. */
    public enum Act {
        OWN, SPAR_A, SPAR_B, DUMMY, DRILL, LIFT, WRAP
    }

    public static final int SKINS = 5;
    public final String id;

    MeleeKind(String id) {
        this.id = id;
    }

    public static MeleeKind of(int ordinal) {
        MeleeKind[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_fighter." + id + ".line." + (b ? "b" : "a");
    }
}
