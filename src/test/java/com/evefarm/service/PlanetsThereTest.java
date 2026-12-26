package com.evefarm.service;

import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetsThereTest {

    private static final int AUTOTROPHS = 2305;
    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final PlanetChains CHAINS = new PlanetChains(CATALOG);

    private static PlanetSystem system(String name, boolean closed, PlanetType... types) {
        List<Planet> planets = IntStream.range(0, types.length)
                .mapToObj(index -> new Planet(1, index + 1, types[index], 3_000)).toList();
        return new PlanetSystem(1, name, "0.5", Space.HIGH, "Here", "Around", closed, planets);
    }

    private static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    @Test
    void thePlanetsAreListedByKindWithoutThoseOfClosedSystems() {
        PlanetsThere there = PlanetsThere.in(List.of(system("Uedama", false, PlanetType.GAS, PlanetType.LAVA),
                system("Sivala", false, PlanetType.GAS), system("Jita", true, PlanetType.ICE)));

        assertEquals(List.of("Uedama I", "Sivala I"), there.of(PlanetType.GAS));
        assertEquals(List.of("Uedama II"), there.of(PlanetType.LAVA));
        assertEquals(List.of(), there.of(PlanetType.ICE));
        assertTrue(there.has(id("Ionic Solutions")));
        assertTrue(there.has(id("Heavy Metals")));
        assertFalse(there.has(id("Planktic Colonies")), "only the closed system has ice");
    }

    @Test
    void whatIsMissingIsOnlyWhatTheProductTakes() {
        PlanetsThere there = PlanetsThere.in(List.of(system("Uedama", false, PlanetType.BARREN)));

        assertEquals(Set.of(), there.missing(CHAINS, id("Mechanical Parts")));
        assertEquals(Set.of(id("Heavy Metals"), id("Non-CS Crystals")), there.missing(CHAINS, id("Robotics")));
        assertTrue(there.canMake(CHAINS, id("Mechanical Parts")));
        assertFalse(there.canMake(CHAINS, id("Robotics")));
        assertTrue(there.canMake(CHAINS, id("Base Metals")));
        assertFalse(there.canMake(CHAINS, AUTOTROPHS));
    }

    @Test
    void theMostAdvancedAreOnlyMadeOnBarrenAndTemperatePlanets() {
        PlanetType[] others = Arrays.stream(PlanetType.values()).filter(type -> !type.hostsHighTech())
                .toArray(PlanetType[]::new);
        int advanced = CHAINS.items(PlanetTier.P4).stream().map(item -> item.typeId())
                .filter(typeId -> !CHAINS.raws(typeId).contains(AUTOTROPHS)).findFirst().orElseThrow();
        PlanetsThere without = PlanetsThere.in(List.of(system("Uedama", false, others)));

        assertEquals(Set.of(), without.missing(CHAINS, advanced));
        assertFalse(without.canMake(CHAINS, advanced));
        assertTrue(PlanetsThere.in(List.of(system("Uedama", false, others),
                system("Sivala", false, PlanetType.BARREN))).canMake(CHAINS, advanced));
    }
}
