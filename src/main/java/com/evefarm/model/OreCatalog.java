package com.evefarm.model;

import java.util.Map;

public record OreCatalog(Map<Integer, Ore> ores, Map<Integer, OreMaterial> materials) {

    public static final OreCatalog EMPTY = new OreCatalog(Map.of(), Map.of());

    public String materialName(int typeId) {
        OreMaterial material = materials.get(typeId);
        return material == null ? "Type #" + typeId : material.name();
    }
}
