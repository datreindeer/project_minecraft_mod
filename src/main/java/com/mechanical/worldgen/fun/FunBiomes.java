package com.mechanical.worldgen.fun;

import net.neoforged.bus.api.IEventBus;

/** The fun biomes and pockets (docs/fun-biomes-plan.md): one class each, registered here before the registries. */
public final class FunBiomes {
    public static void init(IEventBus bus) {
        com.mechanical.worldgen.FunSlotsTest.init(bus);
        GeyserBasin.init(bus);
        GiantsField.init(bus);
        GiantsFieldTest.init(bus);
        Pockets.init(bus);
        PocketsTest.init(bus);
        SunkenForest.init(bus);
        SunkenForestTest.init(bus);
        ElderGrove.init(bus);
        ElderGroveTest.init(bus);
        TrollWood.init(bus);
        TrollWoodTest.init(bus);
        GlowingMarsh.init(bus);
        GlowingMarshTest.init(bus);
    }

    private FunBiomes() {}
}
