package com.evefarm.service;

import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

public record PlanetsThere(Map<PlanetType, List<String>> planets) {

    public static PlanetsThere in(List<PlanetSystem> systems) {
        Map<PlanetType, List<String>> planets = new EnumMap<>(PlanetType.class);
        systems.stream().filter(system -> !system.closed()).forEach(system -> system.planets().forEach(planet ->
                planets.computeIfAbsent(planet.type(), type -> new ArrayList<>()).add(system.nameOf(planet))));
        return new PlanetsThere(planets);
    }

    public List<String> of(PlanetType type) {
        return planets.getOrDefault(type, List.of());
    }

    public boolean has(int rawTypeId) {
        return planets.keySet().stream().anyMatch(type -> type.has(rawTypeId));
    }

    public Set<Integer> missing(PlanetChains chains, int typeId) {
        Set<Integer> missing = new TreeSet<>(chains.raws(typeId));
        missing.removeIf(this::has);
        return missing;
    }

    public boolean canMake(PlanetChains chains, int typeId) {
        return missing(chains, typeId).isEmpty() && (chains.tier(typeId) != PlanetTier.P4
                || planets.keySet().stream().anyMatch(PlanetType::hostsHighTech));
    }
}
