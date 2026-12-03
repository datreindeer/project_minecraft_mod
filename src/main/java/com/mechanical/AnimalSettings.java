package com.mechanical;

/** Wildlife and mob cap numbers. A dedicated server reads them from server.properties (DedicatedServerPropertiesMixin); elsewhere the defaults apply. */
public final class AnimalSettings {
    public static int creatureCap = 50, monsterCap = 140, restockDays = 1, restockMinAnimals = 8;
}
