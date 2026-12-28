package com.evefarm.model;

import java.time.Instant;
import java.util.List;

public record PlanetColony(long characterId, String characterName, long planetId, String planetName,
                           String planetType, long systemId, String systemName, Double security, int upgradeLevel,
                           Instant lastUpdate, List<PlanetPin> pins, List<PlanetRoute> routes) {

    public int planetTypeId() {
        return PlanetType.named(planetType).orElse(PlanetType.TEMPERATE).typeId();
    }
}
