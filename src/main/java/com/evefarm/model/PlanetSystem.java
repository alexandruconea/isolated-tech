package com.evefarm.model;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.util.RomanNumerals;

import java.util.List;

public record PlanetSystem(long id, String name, String security, Space space, String constellation, String region,
                           boolean closed, List<Planet> planets) {

    public String nameOf(Planet planet) {
        return name + " " + RomanNumerals.of(planet.number());
    }

    public PlanetSystem withoutPlanets() {
        return new PlanetSystem(id, name, security, space, constellation, region, closed, List.of());
    }

    public long count(PlanetType type) {
        return planets.stream().filter(planet -> planet.type() == type).count();
    }
}
