package com.evefarm.model;

import java.util.Map;

public record PlanetCatalog(Map<Integer, PlanetSchematic> schematics, Map<Integer, PlanetItem> items) {

    public PlanetItem item(int typeId) {
        PlanetItem item = items.get(typeId);
        return item == null ? new PlanetItem(typeId, "Type #" + typeId, 0, 0, 0) : item;
    }

    public PlanetSchematic schematic(Integer schematicId) {
        return schematicId == null ? null : schematics.get(schematicId);
    }

    public boolean isEmpty() {
        return schematics.isEmpty() || items.isEmpty();
    }
}
