package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.service.PlanetScheme.Kind;
import com.evefarm.service.PlanetScheme.Link;
import com.evefarm.service.PlanetScheme.Node;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetSchemeTest {

    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final PlanetChains CHAINS = new PlanetChains(CATALOG);
    private static final PlanetScheme SCHEME = new PlanetScheme(CHAINS);

    private static Node item(String name) {
        return new Item(PlanetFixtures.typeId(CATALOG, name));
    }

    private static Set<String> names(Collection<Node> nodes) {
        return nodes.stream().map(PlanetSchemeTest::name).collect(Collectors.toCollection(TreeSet::new));
    }

    private static String name(Node node) {
        return switch (node) {
            case Kind(PlanetType type) -> type.toString();
            case Item(int typeId) -> CHAINS.name(typeId);
        };
    }

    private static Map<Node, Double> heights(List<List<Node>> columns) {
        Map<Node, Double> heights = new HashMap<>();
        columns.forEach(column -> IntStream.range(0, column.size())
                .forEach(row -> heights.put(column.get(row), (row + 0.5) / column.size())));
        return heights;
    }

    private static double length(List<List<Node>> columns) {
        Map<Node, Double> heights = heights(columns);
        return SCHEME.links().stream()
                .mapToDouble(link -> Math.abs(heights.get(link.from()) - heights.get(link.to()))).sum();
    }

    @Test
    void everyKindOfPlanetAndEveryItemHasItsPlace() {
        assertEquals(List.of(8, 15, 15, 24, 21, 8), SCHEME.columns().stream().map(List::size).toList());
        assertEquals(91, SCHEME.columns().stream().flatMap(List::stream).distinct().count());
    }

    @Test
    void whatIsProcessedStandsBesideItsRawResource() {
        List<Node> raws = SCHEME.columns().get(1);
        List<Node> processed = SCHEME.columns().get(2);

        for (int row = 0; row < raws.size(); row++) {
            assertTrue(SCHEME.links().contains(new Link(raws.get(row), processed.get(row))), name(raws.get(row)));
        }
    }

    @Test
    void everyLinkGoesToTheRight() {
        Map<Node, Integer> columns = new HashMap<>();
        IntStream.range(0, SCHEME.columns().size())
                .forEach(column -> SCHEME.columns().get(column).forEach(node -> columns.put(node, column)));

        assertTrue(SCHEME.links().stream().allMatch(link -> columns.get(link.from()) < columns.get(link.to())));
        int resources = IntStream.range(0, PlanetType.values().length)
                .map(type -> PlanetType.values()[type].resources().size()).sum();
        int inputs = CATALOG.schematics().values().stream().mapToInt(schematic -> schematic.inputs().size()).sum();
        assertEquals(resources + inputs, SCHEME.links().size());
    }

    @Test
    void theLinksAreMuchShorterThanInTheOrderOfTheNames() {
        List<List<Node>> byName = SCHEME.columns().stream()
                .map(column -> column.stream().sorted(Comparator.comparing(PlanetSchemeTest::name)).toList()).toList();

        assertTrue(length(SCHEME.columns()) < length(byName) * 0.7,
                () -> length(SCHEME.columns()) + " instead of " + length(byName));
    }

    @Test
    void aProductIsMadeFromEverythingBelowIt() {
        assertEquals(Set.of("Base Metals", "Chiral Structures", "Consumer Electronics", "Heavy Metals",
                        "Mechanical Parts", "Noble Metals", "Non-CS Crystals", "Precious Metals", "Reactive Metals",
                        "Toxic Metals", "Barren", "Gas", "Ice", "Lava", "Plasma", "Storm"),
                names(SCHEME.madeFrom(item("Robotics"))));
        assertEquals(Set.of(), SCHEME.madeFrom(new Kind(PlanetType.GAS)));
    }

    @Test
    void aProductGoesIntoEverythingAboveIt() {
        Set<String> uses = names(SCHEME.goesInto(item("Consumer Electronics")));

        assertTrue(uses.contains("Robotics"), uses::toString);
        assertTrue(uses.stream().noneMatch(name -> name.equals("Chiral Structures")), uses::toString);
        assertEquals(Set.of(), SCHEME.goesInto(new Item(CHAINS.items(PlanetTier.P4).getFirst().typeId())));
    }

    @Test
    void aPlanetGoesOnlyIntoWhatItCanMakeByItself() {
        Set<Node> alone = SCHEME.goesInto(new Kind(PlanetType.BARREN));

        assertTrue(alone.contains(item("Reactive Metals")));
        assertTrue(alone.contains(item("Mechanical Parts")), () -> names(alone).toString());
        assertTrue(alone.stream().allMatch(node -> PlanetType.BARREN.resources()
                .containsAll(CHAINS.raws(((Item) node).typeId())) || CHAINS.recipe(((Item) node).typeId()) == null));
        assertTrue(alone.stream().noneMatch(item("Robotics")::equals), "Barren planets have no Heavy Metals");
    }

    @Test
    void theOrderIsTheSameEveryTime() {
        assertEquals(SCHEME.columns(), new PlanetScheme(new PlanetChains(PlanetFixtures.everyRecipe())).columns());
    }

    @Test
    void withoutRecipesThereIsNothingToShow() {
        PlanetScheme empty = new PlanetScheme(new PlanetChains(new PlanetCatalog(Map.of(), Map.of())));

        assertEquals(List.of(), empty.columns());
        assertEquals(List.of(), empty.links());
    }
}
