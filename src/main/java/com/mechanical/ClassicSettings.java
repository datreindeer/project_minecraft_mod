package com.mechanical;

/** The classic.* keys of server.properties (DedicatedServerPropertiesMixin); elsewhere the defaults apply. classic.mainquest is MainQuestSetting. */
public final class ClassicSettings {
    /** classic.treefell: true = a felled tree's logs lie as Felled Log entities; false = it tips over as always but its logs come down as Rough Logs at once. */
    public static boolean treefell = true;
    /** Rough Logs one log block of a felled tree gives in classic.treefell. */
    public static final int ROUGH_LOGS_PER_LOG = 1;

    private ClassicSettings() {}
}
