package com.evefarm.service;

import com.evefarm.esi.SdeApi;
import com.evefarm.esi.dto.SdePlanetDto;
import com.evefarm.esi.dto.SdeSolarSystemDto;
import com.evefarm.util.Parallel;
import com.evefarm.util.RomanNumerals;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class CelestialNameService {

    private static final int PARALLEL_REQUESTS = 8;

    private final SdeApi sde;

    public CelestialNameService(SdeApi sde) {
        this.sde = sde;
    }

    public Optional<String> planet(long planetId) {
        return sde.planet(planetId).flatMap(planet -> sde.solarSystem(planet.solarSystemId())
                .map(system -> name(planet, system)));
    }

    public Map<Long, String> asteroidBelts(long solarSystemId) {
        SdeSolarSystemDto system = sde.solarSystem(solarSystemId).orElse(null);
        Map<Long, String> planetOfBelt = new LinkedHashMap<>();
        if (system != null) {
            for (SdePlanetDto planet : found(system.planetIds())) {
                orNone(planet.asteroidBeltIds()).forEach(belt -> planetOfBelt.put(belt, name(planet, system)));
            }
        }
        Map<Long, String> names = new LinkedHashMap<>();
        Parallel.byItem(planetOfBelt.keySet(), PARALLEL_REQUESTS, sde::asteroidBelt)
                .forEach((id, belt) -> belt.ifPresent(known -> names.put(id, known.ownName() != null ? known.ownName()
                        : planetOfBelt.get(id) + " - Asteroid Belt " + known.number())));
        return names;
    }

    private List<SdePlanetDto> found(List<Long> planetIds) {
        return Parallel.map(orNone(planetIds), PARALLEL_REQUESTS, sde::planet).stream().flatMap(Optional::stream)
                .toList();
    }

    private static String name(SdePlanetDto planet, SdeSolarSystemDto system) {
        return planet.ownName() != null ? planet.ownName() : system.name() + " " + RomanNumerals.of(planet.number());
    }

    private static <T> List<T> orNone(List<T> list) {
        return list == null ? List.of() : list;
    }
}
