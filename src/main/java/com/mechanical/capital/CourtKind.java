package com.mechanical.capital;

/**
 * The Capital's royal family and the castle's servants. {@code id} names the texture (textures/entity/capital/court_&lt;id&gt;.png),
 * the model layer and the geometry method in CapitalCourtGeometry (camelCase of the id). Entity id: capital_&lt;id&gt;.
 * The Princess (age ~9) and the Page (age ~11) are children: smaller model and hitbox, voices and manners to match.
 */
public enum CourtKind {
    KING("king", false, true),
    QUEEN("queen", false, true),
    PRINCE("prince", false, true),
    PRINCESS("princess", true, true),
    STEWARD("steward", false, false),
    MAID("maid", false, false),
    FOOTMAN("footman", false, false),
    PAGE("page", true, false);

    public final String id;
    public final boolean child, royal;

    CourtKind(String id, boolean child, boolean royal) {
        this.id = id;
        this.child = child;
        this.royal = royal;
    }

    public String entityId() {
        return "capital_" + id;
    }
}
