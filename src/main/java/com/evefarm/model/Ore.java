package com.evefarm.model;

import java.util.List;
import java.util.Map;

public record Ore(
        int typeId,
        String name,
        int groupId,
        String family,
        double volume,
        int portionSize,
        boolean onMarket,
        Integer compressedTypeId,
        double compressedVolume,
        Integer batchTypeId,
        double batchVolume,
        Map<Integer, Long> materials
) {

    private static final int ICE_GROUP = 465;
    private static final int GAS_GROUP = 711;
    private static final List<Integer> MOON_GROUPS_BY_RARITY = List.of(1884, 1920, 1921, 1922, 1923);

    public OreKind kind() {
        return switch (groupId) {
            case ICE_GROUP -> OreKind.ICE;
            case GAS_GROUP -> OreKind.GAS;
            default -> MOON_GROUPS_BY_RARITY.contains(groupId) ? OreKind.MOON : OreKind.ORE;
        };
    }

    public String moonRarity() {
        int rarity = MOON_GROUPS_BY_RARITY.indexOf(groupId);
        return rarity < 0 ? "" : "R" + (4 << rarity);
    }
}
