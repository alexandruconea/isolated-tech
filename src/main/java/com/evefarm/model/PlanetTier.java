package com.evefarm.model;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

public enum PlanetTier {
    RAW("P0", "Raw resources", 5, 1032, 1033, 1035),
    P1("P1", "Processed materials", 400, 1042),
    P2("P2", "Refined commodities", 7_200, 1034),
    P3("P3", "Specialized commodities", 60_000, 1040),
    P4("P4", "Advanced commodities", 1_200_000, 1041);

    private final String label;
    private final String description;
    private final double customsValue;
    private final Set<Integer> groupIds;

    PlanetTier(String label, String description, double customsValue, Integer... groupIds) {
        this.label = label;
        this.description = description;
        this.customsValue = customsValue;
        this.groupIds = Set.of(groupIds);
    }

    public String description() {
        return description;
    }

    public double customsValue() {
        return customsValue;
    }

    public PlanetBuilding madeIn() {
        return switch (this) {
            case RAW -> PlanetBuilding.EXTRACTOR;
            case P1 -> PlanetBuilding.BASIC_FACTORY;
            case P2, P3 -> PlanetBuilding.ADVANCED_FACTORY;
            case P4 -> PlanetBuilding.HIGH_TECH_FACTORY;
        };
    }

    public static Optional<PlanetTier> ofGroup(int groupId) {
        return Arrays.stream(values()).filter(tier -> tier.groupIds.contains(groupId)).findFirst();
    }

    @Override
    public String toString() {
        return label;
    }
}
