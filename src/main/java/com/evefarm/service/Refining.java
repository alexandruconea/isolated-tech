package com.evefarm.service;

import com.evefarm.model.Ore;
import com.evefarm.model.OreKind;
import com.evefarm.model.RefiningSetup;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.IntUnaryOperator;

public final class Refining {

    public static final int REPROCESSING = 3385;
    public static final int REPROCESSING_EFFICIENCY = 3389;
    public static final int GAS_DECOMPRESSION = 62452;
    public static final int SIMPLE_ORES = 60377;
    static final IntUnaryOperator ALL_AT_FIVE = skillId -> 5;
    private static final double GAS_BASE = 0.80;

    private final RefiningSetup setup;
    private final IntUnaryOperator levels;

    public Refining(RefiningSetup setup, IntUnaryOperator levels) {
        this.setup = setup;
        this.levels = levels;
    }

    public RefiningSetup setup() {
        return setup;
    }

    public double tax() {
        return setup.tax();
    }

    public double yieldOf(Ore ore) {
        if (ore.kind() == OreKind.GAS) {
            return gasYield();
        }
        return yieldOf(ore.kind(), OreFacts.skill(ore));
    }

    public double yieldOf(OreKind kind, Integer oreSkill) {
        if (!setup.workedOut()) {
            return setup.fixedYield();
        }
        return setup.rig(kind).baseYield(setup.location())
                * (1 + setup.refinery().bonus())
                * (1 + 0.03 * levels.applyAsInt(REPROCESSING))
                * (1 + 0.02 * levels.applyAsInt(REPROCESSING_EFFICIENCY))
                * (1 + 0.02 * (oreSkill == null ? 0 : levels.applyAsInt(oreSkill)))
                * (1 + setup.implant().bonus());
    }

    public double gasYield() {
        if (!setup.workedOut()) {
            return setup.fixedGasYield();
        }
        return setup.refinery().isStructure()
                ? GAS_BASE + setup.refinery().gasBonus() + 0.01 * levels.applyAsInt(GAS_DECOMPRESSION) : 0;
    }

    public Map<Integer, Long> refine(Ore ore, long units) {
        long portions = units / ore.portionSize();
        double yield = yieldOf(ore);
        Map<Integer, Long> materials = new LinkedHashMap<>();
        ore.materials().forEach((typeId, quantity) -> {
            long refined = (long) Math.floor(portions * quantity * yield + 1e-6);
            if (refined > 0) {
                materials.put(typeId, refined);
            }
        });
        return materials;
    }
}
