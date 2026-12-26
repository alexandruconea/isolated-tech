package com.evefarm.model;

import java.time.Instant;
import java.util.Map;

public record PlanetPin(long pinId, int typeId, Map<Integer, Long> contents, Instant installTime,
                        Instant expiryTime, Instant lastCycleStart, Integer schematicId, Program extractor) {

    public record Program(int cycleSeconds, int productTypeId, int quantityPerCycle, int heads) {
    }

    public boolean programmed() {
        return extractor != null && installTime != null && expiryTime != null;
    }
}
