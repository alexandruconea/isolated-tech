package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlan.Colony;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;
import com.evefarm.service.PlanetPlanner.Terms;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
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

class PlanetPlannerTest {

    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final PlanetChains CHAINS = new PlanetChains(CATALOG);
    private static final Market NO_PRICES = new Market(Map.of(), 0);

    private static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    private static PlanetSystem system(long id, Space space, PlanetType... types) {
        List<Planet> planets = new ArrayList<>();
        for (int i = 0; i < types.length; i++) {
            planets.add(new Planet(id, i + 1, types[i], 3_000 + i * 100));
        }
        return new PlanetSystem(id, "System " + id, "0.0", space, "Constellation", "Region", false, planets);
    }

    private static Area area(PlanetSystem... systems) {
        int[][] jumps = new int[systems.length][systems.length];
        for (int from = 0; from < systems.length; from++) {
            for (int to = 0; to < systems.length; to++) {
                jumps[from][to] = Math.abs(from - to);
            }
        }
        return new Area(List.of(systems), jumps);
    }

    private static Colonist colonist(long id, CommandCenter level, int free, Planet... taken) {
        return new Colonist(id, "Pilot " + id, level, 0, free, Set.of(taken));
    }

    private static Terms terms(PlanetTier startFrom, Set<Integer> bought) {
        Map<Space, Double> perHead = Arrays.stream(Space.values())
                .collect(Collectors.toMap(space -> space, space -> 3_000.0));
        return new Terms(perHead, 1, 0.05, startFrom, bought);
    }

    private static PlanetPlanner planner(Area area, List<Colonist> colonists) {
        return new PlanetPlanner(CHAINS, area, colonists, terms(PlanetTier.RAW, Set.of()), NO_PRICES);
    }

    private static void assertSound(PlanetPlan plan, Area area) {
        Map<Colonist, Set<Planet>> used = new HashMap<>();
        Map<Integer, Double> balance = new HashMap<>();
        for (Colony colony : plan.colonies()) {
            assertTrue(colony.design().fits(), () -> "Too much on " + colony.name());
            assertTrue(area.systems().contains(colony.system()) && !colony.system().closed());
            assertTrue(colony.planet().type().resources().containsAll(colony.design().heads().keySet()),
                    () -> colony.design().heads() + " on " + colony.planet());
            assertTrue(used.computeIfAbsent(colony.colonist(), ignored -> new HashSet<>()).add(colony.planet()),
                    () -> colony.colonist().name() + " has two colonies on " + colony.name());
            assertFalse(colony.colonist().taken().contains(colony.planet()));
            assertTrue(colony.design().count(PlanetBuilding.HIGH_TECH_FACTORY) == 0
                    || colony.planet().type().hostsHighTech());
            colony.design().takenAway().forEach((item, units) -> balance.merge(item, units, Double::sum));
            colony.design().brought().forEach((item, units) -> balance.merge(item, -units, Double::sum));
        }
        used.forEach((colonist, planets) -> assertTrue(planets.size() <= colonist.freeColonies()));
        plan.bought().forEach((item, units) -> balance.merge(item, units, Double::sum));
        assertEquals(plan.perHour(), balance.remove(plan.typeId()), 1e-3);
        balance.forEach((item, left) -> assertEquals(0, left, 1e-3, () -> CHAINS.name(item) + " left over"));
    }

    @Test
    void aProductIsMadeFromTheGroundUpWithTheColoniesThereAre() {
        Area area = area(system(1, Space.NULL, BARREN, LAVA, TEMPERATE), system(2, Space.NULL, BARREN, GAS, ICE, LAVA));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 6))).most(id("Robotics"));

        assertSound(plan, area);
        assertTrue(plan.perHour() > 6, () -> "Only " + plan.perHour());
        assertTrue(plan.colonies().size() >= 5);
        assertEquals(Map.of(), plan.bought());
        assertEquals(Set.of(), plan.notHere());
        assertEquals(2, plan.haul().systems());
        assertEquals(2, plan.haul().jumps());
        assertEquals(plan.perHour() * 24, plan.perDay());
    }

    @Test
    void everyProductHasASoundPlan() {
        Area area = area(system(1, Space.HIGH, PlanetType.values()), system(2, Space.LOW, PlanetType.values()));
        List<Colonist> colonists = List.of(colonist(1, CommandCenter.LEVEL_4, 5), colonist(2, CommandCenter.LEVEL_5, 6),
                colonist(3, CommandCenter.LEVEL_3, 2));
        PlanetPlanner planner = planner(area, colonists);

        for (PlanetTier tier : List.of(PlanetTier.P1, PlanetTier.P2, PlanetTier.P3, PlanetTier.P4)) {
            CHAINS.items(tier).forEach(item -> {
                PlanetPlan plan = planner.most(item.typeId());
                assertTrue(plan.isPossible(), item::name);
                assertSound(plan, area);
            });
        }
    }

    @Test
    void theBestCommandCenterRunsTheFactories() {
        Area area = area(system(1, Space.NULL, BARREN, GAS, TEMPERATE, ICE));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_2, 2),
                colonist(2, CommandCenter.LEVEL_5, 3))).most(id("Coolant"));

        assertSound(plan, area);
        assertEquals(Set.of("Pilot 2"), plan.colonies().stream().filter(Colony::isFactory)
                .map(colony -> colony.colonist().name()).collect(Collectors.toSet()));
    }

    @Test
    void whatIsntOnThePlanetsHereIsBought() {
        Area area = area(system(1, Space.NULL, GAS, GAS, GAS));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 3))).most(id("Test Cultures"));

        assertSound(plan, area);
        assertEquals(Set.of(id("Microorganisms")), plan.notHere());
        assertEquals(Set.of(id("Bacteria")), plan.bought().keySet());
        assertEquals(plan.perHour() * 8, plan.bought().get(id("Bacteria")), 1e-6);
    }

    @Test
    void aProcessedMaterialCantBeMadeWithoutItsResource() {
        Area area = area(system(1, Space.NULL, GAS));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 6))).most(id("Bacteria"));

        assertFalse(plan.isPossible());
        assertEquals(Set.of(id("Microorganisms")), plan.notHere());
        assertEquals(List.of(), plan.colonies());
    }

    @Test
    void anAdvancedProductNeedsABarrenOrTemperatePlanet() {
        List<Colonist> colonists = List.of(colonist(1, CommandCenter.LEVEL_5, 6));

        assertFalse(planner(area(system(1, Space.NULL, GAS, LAVA, ICE)), colonists).most(id("Nano-Factory"))
                .isPossible());
        assertTrue(planner(area(system(1, Space.NULL, GAS, LAVA, ICE, TEMPERATE, TEMPERATE)), colonists)
                .most(id("Nano-Factory")).isPossible());
    }

    @Test
    void startingFromBoughtMaterialsTakesOnlyFactories() {
        Area area = area(system(1, Space.HIGH, BARREN, LAVA));
        PlanetPlanner planner = new PlanetPlanner(CHAINS, area, List.of(colonist(1, CommandCenter.LEVEL_5, 6)),
                terms(PlanetTier.P1, Set.of()), NO_PRICES);

        PlanetPlan plan = planner.most(id("Robotics"));

        assertSound(plan, area);
        assertTrue(plan.colonies().stream().allMatch(Colony::isFactory));
        assertEquals(2, plan.colonies().size());
        assertEquals(4, plan.bought().size());
        assertEquals(Set.of(), plan.notHere());
    }

    @Test
    void anItemThatIsBoughtIsntMade() {
        Area area = area(system(1, Space.NULL, BARREN, LAVA, TEMPERATE, GAS, ICE));
        PlanetPlanner planner = new PlanetPlanner(CHAINS, area, List.of(colonist(1, CommandCenter.LEVEL_5, 6)),
                terms(PlanetTier.RAW, Set.of(id("Consumer Electronics"))), NO_PRICES);

        PlanetPlan plan = planner.most(id("Robotics"));

        assertSound(plan, area);
        assertEquals(Set.of(id("Consumer Electronics")), plan.bought().keySet());
        assertFalse(plan.needs().containsKey(id("Toxic Metals")));
    }

    @Test
    void aWantedAmountTakesAsFewColoniesAsItCan() {
        Area area = area(system(1, Space.NULL, BARREN, LAVA, TEMPERATE, GAS, ICE));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 5),
                colonist(2, CommandCenter.LEVEL_5, 5))).forAmount(id("Coolant"), 240);

        assertSound(plan, area);
        assertEquals(240, plan.perDay(), 1e-6);
        assertTrue(plan.colonies().size() <= 2, () -> plan.colonies().size() + " colonies");
        assertEquals(0, plan.extraColonists());
    }

    @Test
    void whatTheCharactersCantDoTakesMoreCharacters() {
        Area area = area(system(1, Space.NULL, BARREN, LAVA, TEMPERATE, GAS, ICE));

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 1)))
                .forAmount(id("Coolant"), 6_000);

        assertSound(plan, area);
        assertEquals(6_000, plan.perDay(), 1e-6);
        assertTrue(plan.extraColonists() >= 1);
        assertTrue(plan.colonies().stream().anyMatch(colony -> colony.colonist().isExtra()));
    }

    @Test
    void thePlanetsACharacterAlreadyUsesStayAsTheyAre() {
        PlanetSystem system = system(1, Space.NULL, GAS, ICE, TEMPERATE);
        Area area = area(system);

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 3, system.planets().get(1))))
                .most(id("Water"));

        assertSound(plan, area);
        assertEquals(2, plan.colonies().size());
    }

    @Test
    void aClosedSystemIsNeverUsed() {
        PlanetSystem open = system(1, Space.HIGH, BARREN);
        PlanetSystem closed = new PlanetSystem(2, "Jita", "0.9", Space.HIGH, "Kimotoro", "The Forge", true,
                system(2, Space.HIGH, BARREN, TEMPERATE, ICE).planets());
        Area area = area(open, closed);

        PlanetPlan plan = planner(area, List.of(colonist(1, CommandCenter.LEVEL_5, 6))).most(id("Water"));

        assertSound(plan, area);
        assertEquals(1, plan.colonies().size());
    }

    @Test
    void theMoneyCountsFeesCustomsAndWhatIsBought() {
        Area area = area(system(1, Space.HIGH, GAS));
        Colonist expert = new Colonist(1L, "Pilot", CommandCenter.LEVEL_5, 5, 1, Set.of());
        Market market = new Market(Map.of(id("Coolant"), 10_000.0, id("Water"), 500.0, id("Electrolytes"), 700.0), 0.04);

        PlanetPlan plan = new PlanetPlanner(CHAINS, area, List.of(expert), terms(PlanetTier.P1, Set.of()), market)
                .most(id("Coolant"));

        double perDay = plan.perDay();
        assertEquals(perDay * 10_000 * 0.96, plan.money().sales(), 1e-3);
        assertEquals(perDay * 8 * (500 + 700), plan.money().purchases(), 1e-3);
        double tax = 0.05 + 0.10 * 0.5;
        assertEquals(perDay * tax * (7_200 + 0.5 * 16 * 400), plan.money().customs(), 1e-3);
        assertEquals(plan.money().sales() - plan.money().purchases() - plan.money().customs(),
                plan.money().profit(), 1e-3);
        assertEquals(plan.colonies().getFirst().design().cost(), plan.money().setup());
    }

    @Test
    void outsideHighSecOnlyTheOwnerOfTheCustomsOfficeIsPaid() {
        Market market = new Market(Map.of(id("Water"), 500.0), 0);
        PlanetPlan plan = new PlanetPlanner(CHAINS, area(system(1, Space.LOW, GAS)),
                List.of(colonist(1, CommandCenter.LEVEL_5, 1)), terms(PlanetTier.RAW, Set.of()), market)
                .most(id("Water"));

        assertEquals(plan.perDay() * 0.05 * 400, plan.money().customs(), 1e-3);
    }

    @Test
    void withoutAPriceThereIsNoProfit() {
        PlanetPlan plan = planner(area(system(1, Space.LOW, GAS)), List.of(colonist(1, CommandCenter.LEVEL_5, 1)))
                .most(id("Water"));

        assertEquals(null, plan.money().profit());
        assertTrue(plan.isPossible());
    }

    @Test
    void whatIsCarriedIsWhatLeavesThePlanetsAndWhatIsBought() {
        PlanetPlan plan = planner(area(system(1, Space.NULL, GAS)), List.of(colonist(1, CommandCenter.LEVEL_5, 1)))
                .most(id("Water"));

        assertEquals(plan.perDay() * 0.19, plan.haul().volumePerDay(), 1e-6);
        assertEquals(0, plan.haul().jumps());
    }
}
