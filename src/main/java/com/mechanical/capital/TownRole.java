package com.mechanical.capital;

/**
 * The people of the Capital's special places (docs/capital-plan.md, "Special places"). {@code id} names the skins
 * (textures/entity/capital/places/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png), the key frames in CapitalPlacesPoses and the dialog lines
 * (entity.mechanical.capital_townsperson.&lt;id&gt;.line.a / .b). The order is the generator's (scripts/gen_capital_places.py asserts it).
 */
public enum TownRole {
    BANKER("banker"), CLERK("clerk"), MONEYCOUNTER("moneycounter"), BANKGUARD("bankguard"),
    ORDERCLERK("orderclerk"),
    LIBRARIAN("librarian"), SCHOLAR("scholar"), MAPMAKER("mapmaker"),
    GLADIATOR("gladiator"), ANNOUNCER("announcer"), BETTAKER("bettaker"),
    JAILER("jailer"), WARDEN("warden"), PRISONER("prisoner"),
    DRILLSERGEANT("drillsergeant"), SOLDIER("soldier"), DICER("dicer"),
    STABLEMASTER("stablemaster"),
    FERRYMAN("ferryman"), CAPTAIN("captain"), BOATCLERK("boatclerk"),
    BARD("bard"), DRUNK("drunk"), CARDPLAYER("cardplayer"), SERVER("server"), TRAVELLER("traveller"),
    FENCE("fence"), PICKPOCKET("pickpocket"), SMUGGLER("smuggler"), DEALER("dealer"),
    BEGGAR("beggar"), URCHIN("urchin");

    public static final int SKINS = 4;
    public final String id;

    TownRole(String id) {
        this.id = id;
    }

    public static TownRole of(int ordinal) {
        TownRole[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_townsperson." + id + ".line." + (b ? "b" : "a");
    }
}
