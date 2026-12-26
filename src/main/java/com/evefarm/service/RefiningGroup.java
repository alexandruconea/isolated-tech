package com.evefarm.service;

import com.evefarm.model.OreKind;

public enum RefiningGroup {
    SIMPLE("Simple ores", Refining.SIMPLE_ORES),
    COHERENT("Coherent ores", 60378),
    VARIEGATED("Variegated ores", 60379),
    COMPLEX("Complex ores", 60380),
    MERCOXIT("Mercoxit", 12189),
    ABYSSAL("Abyssal ores", 60381),
    ERRATIC("Erratic ores", 90040),
    ICE("Ice", OreKind.ICE, 18025, "Every kind of ice"),
    UBIQUITOUS("R4 moon ores", OreKind.MOON, 46152, "Bitumens, Coesite, Sylvite, Zeolites"),
    COMMON("R8 moon ores", OreKind.MOON, 46153, "Cobaltite, Euxenite, Scheelite, Titanite"),
    UNCOMMON("R16 moon ores", OreKind.MOON, 46154, "Chromite, Otavite, Sperrylite, Vanadinite"),
    RARE("R32 moon ores", OreKind.MOON, 46155, "Carnotite, Cinnabar, Pollucite, Zircon"),
    EXCEPTIONAL("R64 moon ores", OreKind.MOON, 46156, "Loparite, Monazite, Xenotime, Ytterbite"),
    GAS("Gas, decompressed", OreKind.GAS, Refining.GAS_DECOMPRESSION, "Every kind of gas");

    private final String label;
    private final OreKind kind;
    private final int skillId;
    private final String ores;

    RefiningGroup(String label, int skillId) {
        this(label, OreKind.ORE, skillId, String.join(", ", OreFacts.familiesRefinedWith(skillId)));
    }

    RefiningGroup(String label, OreKind kind, int skillId, String ores) {
        this.label = label;
        this.kind = kind;
        this.skillId = skillId;
        this.ores = ores;
    }

    public OreKind kind() {
        return kind;
    }

    public String ores() {
        return ores;
    }

    public double yieldIn(Refining refining) {
        return kind == OreKind.GAS ? refining.gasYield() : refining.yieldOf(kind, skillId);
    }

    @Override
    public String toString() {
        return label;
    }
}
