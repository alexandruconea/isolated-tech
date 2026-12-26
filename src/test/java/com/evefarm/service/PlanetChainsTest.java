package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetChainsTest {

    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final IntPredicate NOTHING_READY = item -> false;
    private final PlanetChains chains = new PlanetChains(CATALOG);

    private static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    private Map<String, Double> named(Map<Integer, Double> amounts) {
        return amounts.entrySet().stream()
                .collect(Collectors.toMap(entry -> chains.name(entry.getKey()), Map.Entry::getValue));
    }

    @Test
    void everyItemHasItsTier() {
        assertEquals(List.of(15, 15, 24, 21, 8), Arrays.stream(PlanetTier.values())
                .map(tier -> chains.items(tier).size()).toList());
        assertEquals(PlanetTier.P3, chains.tier(id("Robotics")));
        assertEquals("Bacteria", chains.items(PlanetTier.P1).getFirst().name());
    }

    @Test
    void aProductNeedsEverythingBelowIt() {
        assertEquals(Map.of("Robotics", 3.0, "Mechanical Parts", 10.0, "Consumer Electronics", 10.0,
                        "Reactive Metals", 80.0, "Precious Metals", 80.0, "Toxic Metals", 80.0,
                        "Chiral Structures", 80.0, "Base Metals", 12_000.0, "Noble Metals", 12_000.0),
                named(chains.needs(id("Robotics"), 3, NOTHING_READY)).entrySet().stream()
                        .filter(entry -> !Set.of("Heavy Metals", "Non-CS Crystals").contains(entry.getKey()))
                        .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue)));
        assertEquals(new TreeSet<>(Set.of(id("Base Metals"), id("Noble Metals"), id("Heavy Metals"),
                id("Non-CS Crystals"))), chains.raws(id("Robotics")));
    }

    @Test
    void whatIsBoughtIsntMade() {
        int electronics = id("Consumer Electronics");

        Map<String, Double> needs = named(chains.needs(id("Robotics"), 3, item -> item == electronics));

        assertEquals(10.0, needs.get("Consumer Electronics"));
        assertFalse(needs.containsKey("Toxic Metals"));
        assertTrue(needs.containsKey("Reactive Metals"));
    }

    @Test
    void anItemUsedTwiceInAChainIsAddedUp() {
        Map<String, Double> needs = named(chains.needs(id("Wetware Mainframe"), 1, NOTHING_READY));

        assertEquals(6.0, needs.get("Supercomputers"));
        assertEquals(needs.get("Reactive Metals") * 150, needs.get("Base Metals"), 1e-6);
    }

    @Test
    void aFactoryColonyMakesTheChainFromWhatIsBroughtToIt() {
        ColonyWork work = chains.work(id("Robotics"), item -> chains.tier(item) == PlanetTier.P1);

        assertEquals(Set.of("Reactive Metals", "Precious Metals", "Toxic Metals", "Chiral Structures"),
                named(work.brought()).keySet());
        assertTrue(work.extracted().isEmpty());
        assertEquals(3, work.steps().size());
        assertEquals(1 / 3.0, work.steps().getFirst().factories(), 1e-9);
        assertEquals(4 * 80 / 3.0 * 0.19, work.volumeBrought(), 1e-9);
        assertEquals(3, work.volumeMade());
        assertFalse(work.needsHighTech());
        assertTrue(chains.work(id("Nano-Factory"), item -> chains.tier(item) == PlanetTier.P3).needsHighTech());
    }

    @Test
    void anItemKnowsWhatItIsUsedIn() {
        assertTrue(chains.usedIn(id("Coolant")).contains(id("Supercomputers")));
        assertEquals(List.of(), chains.usedIn(id("Wetware Mainframe")));
    }

    @Test
    void theResourcesOfThePlanetsAreTheOnesTheRecipesStartFrom() {
        Set<Integer> onPlanets = Arrays.stream(PlanetType.values()).flatMap(type -> type.resources().stream())
                .collect(Collectors.toSet());

        assertEquals(onPlanets, chains.items(PlanetTier.RAW).stream().map(item -> item.typeId())
                .collect(Collectors.toSet()));
        assertEquals(List.of("Barren", "Gas", "Lava", "Plasma", "Storm"),
                PlanetType.with(id("Base Metals")).stream().map(PlanetType::toString).toList());
    }
}
