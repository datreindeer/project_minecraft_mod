package com.mechanical.capital;

/**
 * The clergy of the Capital's Cathedral (a Church of the first light) and Temple (an older faith of grove and water), docs/capital-plan.md,
 * "Cathedral and Temple". Each: skin id, genders (1 men, 2 women, 3 both), number of activities. {@code id} names the skins
 * (textures/entity/capital/cleric/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png) and the dialog lines. Order, genders and activity counts are the
 * generator's (scripts/gen_capital_clerics.py asserts them); the activities' meaning is in its KINDS table.
 */
public enum ClericKind {
    ARCHBISHOP("archbishop", 3, 1), PRIEST("priest", 3, 3), MONK("monk", 1, 2), SISTER("sister", 2, 2), CHORISTER("chorister", 3, 1),
    CHOIRCHILD("choirchild", 3, 1), BELLRINGER("bellringer", 3, 1), GRAVEDIGGER("gravedigger", 3, 1), GRAVEKEEPER("gravekeeper", 3, 2),
    MOURNER("mourner", 3, 2), PILGRIM("pilgrim", 3, 2), PALADIN("paladin", 3, 2), ELDER("elder", 3, 2), TEMPLE_PRIEST("temple_priest", 3, 3),
    ACOLYTE("acolyte", 3, 2), SHRINEKEEPER("shrinekeeper", 3, 2);

    public static final int SKINS = 5;
    public final String id;
    private final int genders;
    public final int activities;

    ClericKind(String id, int genders, int activities) {
        this.id = id;
        this.genders = genders;
        this.activities = activities;
    }

    public static ClericKind of(int ordinal) {
        ClericKind[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public boolean has(boolean female) {
        return (genders & (female ? 2 : 1)) != 0;
    }

    /** The size it is drawn at (and its hitbox): the choir's children and the young acolytes are smaller. */
    public float scale() {
        return this == CHOIRCHILD ? 0.70F : this == ACOLYTE ? 0.84F : this == PALADIN ? 1.05F : 1.0F;
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_cleric." + id + ".line." + (b ? "b" : "a");
    }
}
