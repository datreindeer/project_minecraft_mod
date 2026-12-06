package com.mechanical.capital;

/**
 * The Archery Guild's kinds (docs/capital-plan.md, "Archery Guild"). {@code id} names the skins
 * (textures/entity/capital/archer/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png) and the dialog lines. The order is the generator's
 * (scripts/gen_capital_archers.py asserts it). TARGET is the straw butt the range shoots at, a prop and not a person.
 */
public enum ArcherKind {
    GUILDMASTER("guildmaster"), LONGBOW("longbow"), CROSSBOW("crossbow"), HUNTER("hunter"), INSTRUCTOR("instructor"), FLETCHER("fletcher"), BOWYER("bowyer"), KEEPER("keeper"), FALCONER("falconer"), RECRUIT("recruit"), TARGET("target");

    public static final int SKINS = 5;
    public final String id;

    ArcherKind(String id) {
        this.id = id;
    }

    public static ArcherKind of(int ordinal) {
        ArcherKind[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_archer." + id + ".line." + (b ? "b" : "a");
    }
}
