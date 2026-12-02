package com.mechanical.people;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/**
 * A town's resident Wizard: all of {@link Wizard} (fireballs, trade, ride home, Mage Guild, seat) in its own entity type so it
 * can be drawn as a villager in wizard clothes like the rest of the town folk (client.village.TownWizardRenderer).
 */
public class TownWizard extends Wizard {
    public TownWizard(EntityType<? extends TownWizard> type, Level level) {
        super(type, level);
    }
}
