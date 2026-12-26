package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetType;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMap.Gate;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.model.StarSystem;
import com.evefarm.service.PlanetPlanner.Area;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetPlacesTest {

    private static final long JITA = 30_000_142L;
    private static final long PERIMETER = 30_000_144L;
    private static final long MAURASI = 30_000_140L;
    private static final long NEW_CALDARI = 30_000_145L;
    private static final long TAMA = 30_002_813L;
    private static final long KIMOTORO = 20_000_020L;
    private static final int BASE_METALS = 2267;
    private static final int AUTOTROPHS = 2305;

    private static final StarMap MAP = new StarMap(List.of(
            system(JITA, "Jita", 0.95, KIMOTORO, "Kimotoro", "The Forge"),
            system(PERIMETER, "Perimeter", 0.95, KIMOTORO, "Kimotoro", "The Forge"),
            system(MAURASI, "Maurasi", 0.9, KIMOTORO, "Kimotoro", "The Forge"),
            system(NEW_CALDARI, "New Caldari", 1.0, KIMOTORO, "Kimotoro", "The Forge"),
            system(TAMA, "Tama", 0.3, 20_000_412L, "Okakuola", "Black Rise"),
            system(1L, "Nowhere", 0.0, 20_000_999L, "Empty", "Void")),
            List.of(new Gate(JITA, PERIMETER), new Gate(JITA, MAURASI), new Gate(JITA, NEW_CALDARI),
                    new Gate(MAURASI, TAMA)), List.of());

    private final PlanetPlaces places = new PlanetPlaces(() -> MAP);

    private static StarSystem system(long id, String name, double security, long constellationId,
                                     String constellation, String region) {
        return new StarSystem(id, name, security, constellationId, constellation, 1, region, 0, 0, 0, 0, 0);
    }

    private Area area(Kind kind, long id, int jumps) {
        return places.area(places.find(kind, id).orElseThrow(), jumps);
    }

    @Test
    void aConstellationIsAllItsSystems() {
        Area area = area(Kind.CONSTELLATION, KIMOTORO, 0);

        assertEquals(List.of("Jita", "Maurasi", "New Caldari", "Perimeter"),
                area.systems().stream().map(PlanetSystem::name).toList());
        assertTrue(area.systems().getFirst().closed());
        assertEquals(Space.HIGH, area.systems().getFirst().space());
        assertArrayEquals(new int[]{1, 0, 2, 2}, area.jumps()[1]);
        assertEquals("Maurasi IV", area.systems().get(1).nameOf(area.systems().get(1).planets().get(3)));
    }

    @Test
    void aSystemCanTakeItsNeighborsAlong() {
        assertEquals(List.of("Tama"), area(Kind.SYSTEM, TAMA, 0).systems().stream().map(PlanetSystem::name).toList());
        assertEquals(List.of("Jita", "Maurasi", "Tama"),
                area(Kind.SYSTEM, TAMA, 2).systems().stream().map(PlanetSystem::name).toList());
    }

    @Test
    void aWormholeIsFoundByItsNameAndStandsAlone() {
        Place wormhole = places.suggest("j105443", 5).getFirst();

        Area area = places.area(wormhole, 3);

        assertEquals("C1", wormhole.detail());
        assertEquals(1, area.systems().size());
        assertEquals(Space.WORMHOLE, area.systems().getFirst().space());
        assertEquals("C1", area.systems().getFirst().security());
        assertEquals(Optional.of(Space.WORMHOLE), places.system(wormhole.id()).map(PlanetSystem::space));
    }

    @Test
    void aSystemWithoutPlanetsIsntOffered() {
        assertEquals(List.of(), places.suggest("Nowhere", 5));
        assertEquals(List.of(), places.suggest("Empty", 5));
        assertEquals(List.of("Kimotoro"), places.suggest("kimo", 5).stream().map(Place::name).toList());
    }

    @Test
    void theConstellationsKnowTheirPlanets() {
        List<PlanetPlaces.Constellation> constellations = places.constellations();

        assertEquals(List.of("Kimotoro", "Okakuola"),
                constellations.stream().map(constellation -> constellation.place().name()).toList());
        PlanetPlaces.Constellation kimotoro = constellations.getFirst();
        assertEquals("The Forge", kimotoro.region());
        assertEquals(4, kimotoro.systems().size());
        assertEquals(kimotoro.systems().stream().flatMap(system -> system.planets().stream())
                .filter(planet -> planet.type() == PlanetType.OCEANIC).count(), kimotoro.count(PlanetType.OCEANIC));
    }

    @Test
    void whatIsAroundASystemIsItsConstellationOrItselfInAWormhole() {
        Place wormhole = places.suggest("j105443", 1).getFirst();

        assertEquals(Optional.of("Kimotoro"), places.around(PERIMETER).map(Place::name));
        assertEquals(Optional.of(wormhole), places.around(wormhole.id()));
        assertEquals(Optional.empty(), places.around(5L));
    }

    @Test
    void theJumpsAreCountedToEverySystemThatCanBeReached() {
        assertEquals(Map.of(TAMA, 0, MAURASI, 1, JITA, 2, PERIMETER, 3, NEW_CALDARI, 3), places.jumpsFrom(TAMA));
        assertEquals(Map.of(), places.jumpsFrom(5L));
    }

    @Test
    void theNearestPlanetWithAResourceIsFoundOutsideTheArea() {
        Area tama = area(Kind.SYSTEM, TAMA, 0);

        PlanetPlaces.Nearest temperate = places.nearest(tama, AUTOTROPHS).orElseThrow();
        PlanetPlaces.Nearest metals = places.nearest(tama, BASE_METALS).orElseThrow();

        assertEquals(PlanetType.TEMPERATE, temperate.planet().type());
        assertTrue(metals.jumps() <= temperate.jumps());
        assertEquals(Optional.empty(), places.nearest(tama, 1));
    }

    @Test
    void theNearestIsNeverInAClosedSystem() {
        places.nearest(area(Kind.SYSTEM, MAURASI, 0), AUTOTROPHS)
                .ifPresent(nearest -> assertTrue(nearest.system().id() != JITA));
    }
}
