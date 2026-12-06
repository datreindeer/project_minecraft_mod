package com.mechanical.capital;

/**
 * The Capital's guard kinds. {@code id} names the texture (textures/entity/capital/&lt;id&gt;.png), the model layer
 * and the geometry method in CapitalGuardGeometry (camelCase of the id). Officers and above go bare-headed.
 * Entity ids: GUARD keeps "capital_guard", CAPTAIN "capital_guard_captain", the rest "capital_guard_&lt;id&gt;".
 */
public enum GuardKind {
    GUARD("guard", Rank.RANK_AND_FILE),
    SPEARMAN("spearman", Rank.RANK_AND_FILE),
    HALBERDIER("halberdier", Rank.RANK_AND_FILE),
    CROSSBOWMAN("crossbowman", Rank.RANK_AND_FILE),
    SERGEANT("sergeant", Rank.OFFICER),
    CAPTAIN("captain", Rank.OFFICER),
    ROYAL_GUARD("royal_guard", Rank.ROYAL),
    ROYAL_SHIELD("royal_shield", Rank.ROYAL),
    ROYAL_CHAMPION("royal_champion", Rank.ROYAL_OFFICER),
    GENERAL("general", Rank.ROYAL_OFFICER);

    public enum Rank { RANK_AND_FILE, OFFICER, ROYAL, ROYAL_OFFICER }

    public final String id;
    public final Rank rank;

    GuardKind(String id, Rank rank) {
        this.id = id;
        this.rank = rank;
    }

    public String entityId() {
        return this == GUARD ? "capital_guard" : "capital_guard_" + id;
    }

    /** Bare-headed (no helm): officers and the royal officers. */
    public boolean bareHead() {
        return rank == Rank.OFFICER || rank == Rank.ROYAL_OFFICER;
    }

    public boolean royal() {
        return rank == Rank.ROYAL || rank == Rank.ROYAL_OFFICER;
    }
}
