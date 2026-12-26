package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.Refinery;
import com.evefarm.model.RefiningSetup;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.OreShopping.Plan;
import com.evefarm.service.OreShopping.Purchase;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static com.evefarm.model.OreFixture.ISOGEN;
import static com.evefarm.model.OreFixture.OMBER;
import static com.evefarm.model.OreFixture.PYERITE;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.TRITANIUM;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreShoppingTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE, OMBER);
    private static final Refining FULL = new Refining(RefiningSetup.fixed(1, 1), skill -> 0);

    private static Prices prices(Map<Integer, Double> prices, double forSale) {
        Map<Integer, MarketQuote> quotes = new HashMap<>();
        prices.forEach((typeId, price) -> quotes.put(typeId,
                MarketPriceServiceTest.quote(typeId, price, price, forSale, forSale, 9)));
        return new Prices(MarketPlace.JITA, quotes, Map.of(), Instant.EPOCH, false, 0);
    }

    @Test
    void theCheapestOreThatGivesTheMineralIsBought() {
        Prices prices = prices(Map.of(62516, 10.0, 62520, 20.0, TRITANIUM, 5.0, PYERITE, 100.0), 1e9);

        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, FULL, prices, true);

        assertEquals(List.of(new Purchase(62516, "Compressed Veldspar", 1_000, 10, 1.0, true)), plan.purchases());
        assertEquals(10_000, plan.cost(), 1e-9);
        assertEquals(20_000, plan.directCost());
        assertEquals(40, plan.directVolume(), 1e-9);
        assertEquals(1, plan.volume(), 1e-9);
        assertEquals(Map.of(), plan.leftOver());
        assertEquals(Map.of(), plan.missing());
    }

    @Test
    void theRestIsBoughtAsMineralsWhenThatIsCheaperThanAnotherBatch() {
        Prices prices = prices(Map.of(62516, 10.0, TRITANIUM, 5.0), 1e9);

        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 4_010L), CATALOG, FULL, prices, true);
        assertEquals(List.of(new Purchase(62516, "Compressed Veldspar", 1_000, 10, 1.0, true),
                new Purchase(TRITANIUM, "Tritanium", 10, 5, 0.1, false)), plan.purchases());

        Plan onlyOre = OreShopping.plan(Map.of(TRITANIUM, 4_010L), CATALOG, FULL, prices, false);
        assertEquals(1_100, onlyOre.purchases().getFirst().units());
        assertEquals(Map.of(TRITANIUM, 390L), onlyOre.leftOver());
        assertEquals(Map.of(), onlyOre.missing());
    }

    @Test
    void oneOreCanCoverSeveralMinerals() {
        Prices prices = prices(Map.of(62516, 10.0, 62520, 12.0, 62532, 30.0, TRITANIUM, 5.0, PYERITE, 30.0,
                ISOGEN, 60.0), 1e9);

        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 15_000L, PYERITE, 11_000L), CATALOG, FULL, prices, true);

        assertEquals(List.of(new Purchase(62520, "Compressed Scordite", 10_000, 12, 15.0, true)), plan.purchases());
    }

    @Test
    void noMoreIsBoughtThanThereIsForSale() {
        Prices prices = prices(Map.of(62516, 10.0, TRITANIUM, 5.0), 500);
        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, FULL, prices, true);
        assertEquals(500, plan.purchases().getFirst().units());
        assertEquals(new Purchase(TRITANIUM, "Tritanium", 2_000, 5, 20, false), plan.purchases().get(1));

        Plan onlyOre = OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, FULL, prices, false);
        assertEquals(500, onlyOre.purchases().getFirst().units());
        assertEquals(Map.of(TRITANIUM, 2_000L), onlyOre.missing());
    }

    @Test
    void aMineralNobodySellsIsReported() {
        Plan plan = OreShopping.plan(Map.of(OreFixture.MEXALLON, 100L), CATALOG, FULL, prices(Map.of(), 0), true);
        assertEquals(List.of(), plan.purchases());
        assertEquals(Map.of(OreFixture.MEXALLON, 100L), plan.missing());
        assertNull(plan.directCost());
        assertEquals(Plan.NOTHING, OreShopping.plan(Map.of(TRITANIUM, 0L), CATALOG, FULL, prices(Map.of(), 0), true));
    }

    @Test
    void theRefineryTaxCanMakeMineralsCheaper() {
        Prices prices = prices(Map.of(62516, 19.0, TRITANIUM, 5.0), 1e9);
        Refining taxed = new Refining(new RefiningSetup(false, 1, 1, null, Refinery.Implant.NONE, Refinery.STATION,
                Refinery.Location.HIGH, Refinery.Rig.NONE, Refinery.Rig.NONE, Refinery.Rig.NONE, 0.1), skill -> 0);
        assertTrue(OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, FULL, prices, true).purchases().getFirst()
                .ore());
        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, taxed, prices, true);
        assertEquals(List.of("Tritanium"), plan.purchases().stream().map(Purchase::name).toList());
        Plan onlyOre = OreShopping.plan(Map.of(TRITANIUM, 4_000L), CATALOG, taxed, prices, false);
        assertEquals(2_000, onlyOre.refiningFees(), 1e-9);
        assertEquals(21_000, onlyOre.cost(), 1e-9);
    }

    @Test
    void theSolverFindsTheCheapestMix() {
        double[][] rows = {{-10, 1, 2, 0}, {-12, 3, 1, 0}, {4, -1, 0, 0}};
        double[] amounts = OreShopping.solve(rows, new double[]{0, 3, 2, 5});
        assertArrayEquals(new double[]{2.8, 3.6, 0}, amounts, 1e-9);
    }

    @Test
    void manyOresAndMineralsAreCoveredAndNeverDearerThanMinerals() {
        Random random = new Random(7);
        Map<Integer, Ore> ores = new HashMap<>();
        List<Integer> minerals = List.of(TRITANIUM, PYERITE, OreFixture.MEXALLON, ISOGEN, 16634);
        Map<Integer, Double> prices = new HashMap<>(Map.of(TRITANIUM, 4.0, PYERITE, 20.0,
                OreFixture.MEXALLON, 60.0, ISOGEN, 150.0, 16634, 900.0));
        long forSale = 200_000;
        for (int i = 0; i < 150; i++) {
            Map<Integer, Long> materials = new HashMap<>();
            double value = 0;
            for (int part = 0; part < 1 + random.nextInt(4); part++) {
                int mineral = minerals.get(random.nextInt(minerals.size()));
                long amount = 1 + random.nextInt(4_000);
                materials.put(mineral, amount);
            }
            for (Map.Entry<Integer, Long> material : materials.entrySet()) {
                value += prices.get(material.getKey()) * material.getValue();
            }
            ores.put(1_000 + i, OreFixture.ore(1_000 + i, "Ore " + i, 462, "Veldspar", 1, 100, 5_000 + i, null,
                    materials));
            prices.put(5_000 + i, value / 100 * (0.7 + random.nextDouble()));
        }
        OreCatalog catalog = new OreCatalog(ores, OreFixture.catalog().materials());
        Map<Integer, Long> wanted = Map.of(TRITANIUM, 12_345_678L, PYERITE, 3_210_987L, OreFixture.MEXALLON, 765_432L,
                ISOGEN, 54_321L, 16634, 777L);
        Refining refining = new Refining(RefiningSetup.fixed(0.87, 0.9), skill -> 0);

        Plan plan = OreShopping.plan(wanted, catalog, refining, prices(prices, forSale), true);

        assertEquals(Map.of(), plan.missing());
        assertTrue(plan.cost() < plan.directCost(), plan.cost() + " of " + plan.directCost());
        Map<Integer, Long> got = new HashMap<>();
        for (Purchase purchase : plan.purchases()) {
            if (purchase.ore()) {
                assertTrue(purchase.units() <= forSale);
                refining.refine(ores.get(purchase.typeId() - 4_000), purchase.units())
                        .forEach((typeId, amount) -> got.merge(typeId, amount, Long::sum));
            } else {
                got.merge(purchase.typeId(), purchase.units(), Long::sum);
            }
        }
        wanted.forEach((typeId, amount) -> assertTrue(got.getOrDefault(typeId, 0L) >= amount, "type " + typeId));
        assertTrue(plan.purchases().stream().filter(purchase -> purchase.ore() && purchase.units() < forSale)
                .count() <= wanted.size(), "no odds and ends beside the ores that are bought out");
    }

    @Test
    void anOreThatTurnsIntoARandomMineralIsNeverBought() {
        Ore random = OreFixture.ore(90041, "Prismaticite", 4915, "Prismaticite", 40, 100, 90042, null,
                Map.of(TRITANIUM, 95_128L));
        Prices prices = prices(Map.of(90042, 1.0, TRITANIUM, 5.0), 1e9);
        Plan plan = OreShopping.plan(Map.of(TRITANIUM, 4_000L), OreFixture.catalog(random), FULL, prices, true);
        assertEquals(List.of("Tritanium"), plan.purchases().stream().map(Purchase::name).toList());
    }

    @Test
    void anOreThatSavesNextToNothingIsLeftOut() {
        Prices prices = prices(Map.of(62516, 10.0, 62520, 30.0, TRITANIUM, 5.0, PYERITE, 30.1), 1e9);
        Map<Integer, Long> wanted = Map.of(TRITANIUM, 40_000_000L, PYERITE, 1_100L);
        Plan plan = OreShopping.plan(wanted, CATALOG, FULL, prices, true);
        assertEquals(List.of("Compressed Veldspar", "Pyerite"),
                plan.purchases().stream().map(Purchase::name).toList());
        assertEquals(List.of("Compressed Veldspar", "Compressed Scordite"),
                OreShopping.plan(wanted, CATALOG, FULL, prices, false).purchases().stream().map(Purchase::name).toList());
    }
}
