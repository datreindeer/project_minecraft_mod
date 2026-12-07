package com.mechanical.capital;

/**
 * The Capital's citizens (docs/capital-plan.md, "Nobles, shops, forecourt and catacombs"). {@code id} names the skins
 * (textures/entity/capital/citizens/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png), the key frames in CapitalCitizenPoses and the dialog lines
 * (entity.mechanical.capital_citizen.&lt;id&gt;.line.a / .b). The order is the generator's (scripts/gen_capital_citizens.py asserts it).
 */
public enum CitizenRole {
    NOBLE("noble"), YOUNGNOBLE("youngnoble"), NOBLECHILD("noblechild"), ATTENDANT("attendant"), HOUSEGUARD("houseguard"),
    JEWELLER("jeweller"), BOOKSELLER("bookseller"), FURRIER("furrier"), HATTER("hatter"), SPICER("spicer"), CURIO("curio"),
    WEAPONSELLER("weaponseller"), TOYMAKER("toymaker"), CHANDLER("chandler"), CHEESEWINE("cheesewine"), PORTER("porter"),
    PETITIONER("petitioner"), REFUGEE("refugee"), REFUGEECHILD("refugeechild"), PEDLAR("pedlar"), MERCENARY("mercenary"), TENTDWELLER("tentdweller"),
    RATCATCHER("ratcatcher"), TOMBKEEPER("tombkeeper"), SEWERCLEANER("sewercleaner"), GRAVEROBBER("graverobber"),
    POTTER("potter"), WEAVER("weaver"), CARPENTER("carpenter"), COOPER("cooper"), LEATHERWORKER("leatherworker"), COBBLER("cobbler"),
    GLASSBLOWER("glassblower"), BASKETWEAVER("basketweaver");

    public static final int SKINS = 4;
    public final String id;

    CitizenRole(String id) {
        this.id = id;
    }

    public static CitizenRole of(int ordinal) {
        CitizenRole[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public boolean child() {
        return this == NOBLECHILD || this == REFUGEECHILD;
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_citizen." + id + ".line." + (b ? "b" : "a");
    }
}
