package com.mechanical.capital;

/**
 * The Mage Guild's kinds (docs/capital-plan.md, "Mage Guild"). {@code id} names the skins (textures/entity/capital/mage/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png), the key frames in
 * the dialog lines (entity.mechanical.capital_mage.&lt;id&gt;.line.a / .b). The order is the generator's
 * (scripts/gen_capital_mages.py asserts it). The guild's head is the old {@code people.GuildMaster}, not one of these.
 */
public enum MageKind {
    PYROMANCER("pyromancer"), CRYOMANCER("cryomancer"), STORMCALLER("stormcaller"), GEOMANCER("geomancer"), ILLUSIONIST("illusionist"), ENCHANTER("enchanter"), ALCHEMIST("alchemist"), HEALER("healer"), SUMMONER("summoner"), DIVINER("diviner"), ARCHIVIST("archivist"), APPRENTICE("apprentice"), WARDEN("warden");

    public static final int SKINS = 5;
    public final String id;

    MageKind(String id) {
        this.id = id;
    }

    public static MageKind of(int ordinal) {
        MageKind[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_mage." + id + ".line." + (b ? "b" : "a");
    }
}
