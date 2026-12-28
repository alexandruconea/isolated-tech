package com.evefarm.service;

import com.evefarm.model.Planet;
import com.evefarm.model.PlanetType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static com.evefarm.model.PlanetType.BARREN;
import static com.evefarm.model.PlanetType.GAS;
import static com.evefarm.model.PlanetType.ICE;
import static com.evefarm.model.PlanetType.LAVA;
import static com.evefarm.model.PlanetType.TEMPERATE;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetAtlasTest {

    private static final long JITA = 30_000_142L;
    private static final long THERA = 31_000_005L;

    @Test
    void aSystemHasItsPlanetsInOrder() {
        List<Planet> planets = PlanetAtlas.planetsOf(JITA);

        assertEquals(List.of(BARREN, BARREN, TEMPERATE, GAS, GAS, LAVA, ICE, BARREN),
                planets.stream().map(Planet::type).toList());
        assertEquals(new Planet(JITA, 4, GAS, 18_890), planets.get(3));
        assertTrue(PlanetAtlas.isClosed(JITA));
        assertFalse(PlanetAtlas.isClosed(30_000_144L));
    }

    @Test
    void aPlanetThatCantBeColonisedIsLeftOutAndTheOthersKeepTheirNumbers() {
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 8, 9, 10, 11),
                PlanetAtlas.planetsOf(30_000_379L).stream().map(Planet::number).toList());
    }

    @Test
    void aSystemWithoutPlanetsHasNone() {
        assertEquals(List.of(), PlanetAtlas.planetsOf(1L));
    }

    @Test
    void everySystemHasPlanetsThatCanBeColonised() {
        assertTrue(PlanetAtlas.systems().size() > 7_900);
        for (long system : PlanetAtlas.systems()) {
            List<Planet> planets = PlanetAtlas.planetsOf(system);
            assertFalse(planets.isEmpty(), () -> "No planets in " + system);
            assertTrue(planets.stream().allMatch(planet -> planet.radiusKm() > 0 && planet.radiusKm() < 500_000),
                    () -> "Wrong size in " + system + ": " + planets);
        }
    }

    @Test
    void aWormholeKnowsItsClass() {
        Set<String> kinds = PlanetAtlas.wormholes().stream().map(PlanetAtlas.Wormhole::kind)
                .collect(Collectors.toSet());

        assertEquals(Set.of("C1", "C2", "C3", "C4", "C5", "C6"), kinds);
        assertEquals("C1", PlanetAtlas.wormholes().stream().filter(wormhole -> wormhole.name().equals("J105443"))
                .findFirst().orElseThrow().kind());
    }

    @Test
    void aShatteredWormholeHasNoPlanetsToColonise() {
        assertEquals(List.of(), PlanetAtlas.planetsOf(THERA));
        assertTrue(PlanetAtlas.wormholes().stream().noneMatch(wormhole -> wormhole.systemId() == THERA));
        assertTrue(PlanetAtlas.wormholes().stream()
                .noneMatch(wormhole -> PlanetAtlas.planetsOf(wormhole.systemId()).isEmpty()));
    }

    @Test
    void everyResourceIsOnSomePlanet() {
        assertEquals(15, Arrays.stream(PlanetType.values()).flatMap(type -> type.resources().stream())
                .distinct().count());
    }
}
