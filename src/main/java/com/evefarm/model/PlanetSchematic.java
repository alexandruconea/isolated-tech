package com.evefarm.model;

import java.util.Map;

public record PlanetSchematic(int schematicId, String name, int cycleSeconds, int outputTypeId, int outputQuantity,
                              Map<Integer, Integer> inputs) {
}
