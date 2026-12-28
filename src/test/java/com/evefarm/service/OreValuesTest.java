package com.evefarm.service;

import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.OreKind;
import com.evefarm.model.OrePlace.Empire;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.RefiningSetup;
import com.evefarm.model.SellingFees;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.OreValues.Choice;
import com.evefarm.service.OreValues.Row;
import com.evefarm.service.OreValues.Terms;
import com.evefarm.service.OreValues.Way;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.evefarm.model.OreFixture.CLEAR_ICICLE;
import static com.evefarm.model.OreFixture.FULLERITE_C50;
import static com.evefarm.model.OreFixture.OMBER;
import static com.evefarm.model.OreFixture.SCORDITE;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class OreValuesTest {

    private static final OreCatalog CATALOG = OreFixture.catalog(VELDSPAR, SCORDITE, FULLERITE_C50);
    private static final Refining HALF = new Refining(RefiningSetup.fixed(0.5, 0.9), skill -> 0);
    private static final Ore BETTER_VELDSPAR = OreFixture.ore(17470, "Veldspar II-Grade", 462, "Veldspar", 0.1, 100,
            62517, null, Map.of(34, 420L));
    private static final Ore POOR_VELDSPAR = OreFixture.ore(92371, "Veldspar 0-Grade", 462, "Veldspar", 0.1, 100,
            null, null, Map.of(34, 200L));
    private static final Choice ANYWHERE = new Choice(EnumSet.allOf(Space.class), null, false);

    private static Terms terms(double fees) {
        return new Terms(MarketPrice.TRADED, 1_000, 500, fees);
    }

    private static List<String> names(List<Ore> ores) {
        return ores.stream().map(Ore::name).toList();
    }

    @Test
    void everyWayToSellIsWorkedOutForTheAmountMined() {
        Prices prices = RefiningTest.prices(Map.of(34, 4.0, 1230, 6.0, 62516, 7.0, 62568, 900.0));

        Row row = OreValues.row(VELDSPAR, CATALOG, prices, HALF, terms(0));

        assertEquals(10_000, row.units());
        assertEquals(Map.of(34, 20_000.0), row.materials());
        assertEquals(80_000, row.refined().value(), 1e-6);
        assertEquals(60_000, row.raw().value(), 1e-6);
        assertEquals(70_000, row.compressed().value(), 1e-6);
        assertEquals(90_000, row.batch().value(), 1e-6);
        assertEquals(Way.REFINE, row.way(), "batches are no longer made");
        assertEquals(80, row.perCubicMetre(), 1e-9);
        assertEquals(80 * 500 * 60, row.perHour(), 1e-6);
        assertEquals(200, row.soldPerDay(), 1e-9, "1,000 raw and 1,000 compressed, 0.1 m3 each");
        assertNull(row.decompressed());
    }

    @Test
    void theFeesAreTakenFromEverythingAndTheTaxOnlyFromRefining() {
        Prices prices = RefiningTest.prices(Map.of(34, 4.0, 62516, 7.9));
        Row row = OreValues.row(VELDSPAR, CATALOG, prices, HALF, terms(0.1));
        assertEquals(72_000, row.refined().value(), 1e-6);
        assertEquals(71_100, row.compressed().value(), 1e-6);
        assertNull(row.raw().value());
        assertEquals(Way.REFINE, row.way());
    }

    @Test
    void aDoubtfulPriceIsShownButNeverTheBest() {
        Prices prices = new Prices(MarketPlace.JITA,
                Map.of(34, MarketPriceServiceTest.quote(34, 4.0, 3.0, 1e9, 1e9, 30),
                        1230, MarketPriceServiceTest.quote(1230, 900.0, 1.0, 10, 10, 1)),
                Map.of(1230, new Traded(6.0, 1_000, null)), Instant.EPOCH, false, 0);

        Row row = OreValues.row(VELDSPAR, CATALOG, prices, HALF, new Terms(MarketPrice.SELL_MIN, 1_000, 0, 0));

        assertEquals(9_000_000, row.raw().value(), 1e-6);
        assertEquals("It asks 150.0 times what it really sells for, 6.00 ISK", row.raw().doubt());
        assertEquals(Way.REFINE, row.way());
        assertNull(row.perHour(), "no mining speed is set");
    }

    @Test
    void aMaterialNobodyBuysMakesTheRefinedValueDoubtful() {
        Ore odd = OreFixture.ore(76373, "Nesosilicate Rakovene", 4030, "Rakovene", 0.5, 100, null, null,
                Map.of(34, 1_500L, 35, 65L));
        Map<Integer, Traded> traded = Map.of(34, new Traded(4.0, 1e9, null), 35, new Traded(8_000.0, 2, null));
        Prices prices = new Prices(MarketPlace.JITA, Map.of(), traded, Instant.EPOCH, false, 0);

        Row row = OreValues.row(odd, CATALOG, prices, HALF, terms(0));
        assertEquals(20 * 0.5 * (1_500 * 4 + 65 * 8_000), row.refined().value(), 1e-6);
        assertEquals("Pyerite: only 60 were bought in the last 30 days", row.refined().doubt());
        assertNull(row.best());

        Ore usual = OreFixture.ore(1, "Usual", 462, "Veldspar", 0.5, 100, null, null, Map.of(34, 1_500_000L, 35, 65L));
        assertNull(OreValues.row(usual, CATALOG, prices, HALF, terms(0)).refined().doubt(),
                "it is only a small part of the value");
    }

    @Test
    void theFeesDependOnThePrice() {
        SellingFees fees = new SellingFees("Trader", 0.034, 0.015);
        assertEquals(0.049, OreValues.fees(fees, MarketPrice.TRADED), 1e-9);
        assertEquals(0.049, OreValues.fees(fees, MarketPrice.SELL_MIN), 1e-9);
        assertEquals(0.034, OreValues.fees(fees, MarketPrice.BUY_MAX), 1e-9);
    }

    @Test
    void gasIsSoldAndNeverRefined() {
        Prices prices = RefiningTest.prices(Map.of(30370, 6_000.0, 62399, 6_500.0));
        Row row = OreValues.row(FULLERITE_C50, CATALOG, prices, HALF, terms(0));
        assertNull(row.refined().value());
        assertEquals(6_000_000, row.raw().value(), 1e-6);
        assertEquals(5_400_000, row.decompressed(), 1e-6);
        assertEquals(Way.COMPRESSED, row.way());
    }

    @Test
    void anOreWithoutPricesHasNoValue() {
        Row row = OreValues.row(SCORDITE, CATALOG, Prices.NONE, HALF, terms(0));
        assertNull(row.refined().value());
        assertNull(row.best());
        assertNull(row.way());
        assertNull(row.perCubicMetre());
        assertNull(row.perHour());
        assertNull(row.soldPerDay());
    }

    @Test
    void improvedVersionsAreShownWhenAsked() {
        List<Ore> ores = List.of(VELDSPAR, BETTER_VELDSPAR, POOR_VELDSPAR, SCORDITE, CLEAR_ICICLE, FULLERITE_C50);
        assertEquals(List.of("Veldspar", "Veldspar 0-Grade", "Scordite"),
                names(OreValues.chosen(ores, OreKind.ORE, ANYWHERE)));
        assertEquals(List.of("Veldspar", "Veldspar II-Grade", "Veldspar 0-Grade", "Scordite"),
                names(OreValues.chosen(ores, OreKind.ORE, new Choice(EnumSet.allOf(Space.class), null, true))));
        assertEquals(List.of("Fullerite-C50"), names(OreValues.chosen(ores, OreKind.GAS, ANYWHERE)));
    }

    @Test
    void oresAreChosenByWhereTheyAreFound() {
        List<Ore> ores = List.of(VELDSPAR, OMBER, POOR_VELDSPAR);
        assertEquals(List.of("Omber"), names(OreValues.chosen(ores, OreKind.ORE,
                new Choice(Set.of(Space.LOW), null, true))));
        assertEquals(List.of("Omber"), names(OreValues.chosen(ores, OreKind.ORE,
                new Choice(Set.of(Space.LOW), Empire.GALLENTE, true))));
        assertEquals(List.of(), names(OreValues.chosen(ores, OreKind.ORE,
                new Choice(Set.of(Space.LOW), Empire.AMARR, true))));
        assertEquals(List.of("Veldspar", "Omber", "Veldspar 0-Grade"), names(OreValues.chosen(ores, OreKind.ORE,
                new Choice(Set.of(Space.HIGH), Empire.AMARR, true))));
    }

    @Test
    void oresThatCantBeSoldOrRefinedAreLeftOut() {
        Ore odd = OreFixture.ore(1, "Odd Mutanite", 9_999, "Mutanite", 1, 100, null, null, Map.of());
        assertEquals(List.of(), OreValues.chosen(List.of(odd), OreKind.ORE, ANYWHERE));
        assertEquals(Set.of(1230, 34, 62516, 62568, 30370, 62399),
                OreValues.pricedTypes(List.of(VELDSPAR, FULLERITE_C50)));
    }
}
