package com.mechanical.capital;

/**
 * The Capital's worker jobs (docs/capital-plan.md, "Workers"). {@code id} names the skins
 * (textures/entity/capital/worker/&lt;id&gt;_&lt;m|f&gt;_&lt;n&gt;.png), the key frames in CapitalWorkerPoses and the dialog lines
 * (entity.mechanical.capital_worker.&lt;id&gt;.line.a / .b). The order is the generator's (scripts/gen_capital_workers.py asserts it).
 */
public enum WorkerJob {
    BLACKSMITH("blacksmith"), BAKER("baker"), BUTCHER("butcher"), FISHER("fisher"), DOCKER("docker"), SHIPWRIGHT("shipwright"),
    STONEMASON("stonemason"), TAILOR("tailor"), SELLER("seller"), INNKEEPER("innkeeper"), SCRIBE("scribe"), APOTHECARY("apothecary"),
    FARMER("farmer"), WATERCARRIER("watercarrier"), SWEEPER("sweeper"), LAMPLIGHTER("lamplighter"), CRIER("crier"), CARTER("carter"),
    CARETAKER("caretaker"), CLEANER("cleaner"), COOK("cook"), STABLEHAND("stablehand"), GARDENER("gardener"), LAUNDRESS("laundress"),
    CANDLEKEEPER("candlekeeper"), WOODCUTTER("woodcutter");

    public static final int SKINS = 5;
    public final String id;

    WorkerJob(String id) {
        this.id = id;
    }

    public static WorkerJob of(int ordinal) {
        WorkerJob[] all = values();
        return all[Math.floorMod(ordinal, all.length)];
    }

    public String line(boolean b) {
        return "entity.mechanical.capital_worker." + id + ".line." + (b ? "b" : "a");
    }
}
