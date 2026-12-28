package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.IndustryActivity;
import com.evefarm.model.ItemKind;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import com.evefarm.model.RefiningSetup;
import com.evefarm.model.SolarSystem;
import com.evefarm.model.TypeQuantity;
import com.evefarm.service.GasReactionService.Ingredient;
import com.evefarm.service.GasReactionService.Reactions;
import com.evefarm.service.GasReactionService.Row;
import com.evefarm.service.GasReactionService.Site;
import com.evefarm.service.IndustryCalculator.Facility;
import com.evefarm.service.IndustryCalculator.Security;
import com.evefarm.service.IndustryCalculator.Structure;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.OreValues.Terms;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.evefarm.model.OreFixture.FULLERITE_C50;
import static com.evefarm.model.OreFixture.VELDSPAR;
import static com.evefarm.service.MarketPriceServiceTest.quote;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class GasReactionServiceTest {

    private static final int BLOCK = 4247;
    private static final int POLYMER = 30309;
    private static final Ore FULLERITE_C60 = OreFixture.ore(30371, "Fullerite-C60", 711, "Harvestable Cloud", 2, 1,
            null, null, Map.of());
    private static final OreCatalog CATALOG = OreFixture.catalog(FULLERITE_C50, FULLERITE_C60, VELDSPAR);
    private static final SolarSystem TAMA = new SolarSystem(30002813, "Tama", 0.3, "The Citadel");
    private static final Refining REFINING = new Refining(RefiningSetup.fixed(0.9, 0.9), skill -> 0);
    private static final IndustryActivity GRAPHENE = new IndustryActivity(46161, IndustryActivity.REACTION, 10_800,
            List.of(new TypeQuantity(BLOCK, 5), new TypeQuantity(30370, 100), new TypeQuantity(30371, 50)),
            List.of(new TypeQuantity(POLYMER, 120)), Map.of(), List.of());

    private final IndustryCatalogService industryCatalog = mock(IndustryCatalogService.class);
    private final IndustryMarketService industryMarket = mock(IndustryMarketService.class);
    private SettingsDao settings;
    private GasReactionService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        service = new GasReactionService(industryCatalog, industryMarket, settings);
        when(industryCatalog.reactionsUsing(any())).thenReturn(List.of(GRAPHENE,
                new IndustryActivity(1, IndustryActivity.REACTION, 1, List.of(), List.of(), Map.of(), List.of())));
        when(industryCatalog.names(any())).thenReturn(Map.of(BLOCK, "Nitrogen Fuel Block", 30370, "Fullerite-C50",
                30371, "Fullerite-C60", POLYMER, "Graphene Nanoribbons"));
        when(industryCatalog.kind(anyInt())).thenReturn(Optional.empty());
        when(industryCatalog.findSystem("Tama")).thenReturn(Optional.of(TAMA));
        when(industryMarket.costIndex(TAMA.systemId(), "reaction")).thenReturn(0.02);
        when(industryMarket.adjustedPrices()).thenReturn(Map.of(BLOCK, 100.0, 30370, 1.0));
    }

    private static Reactions reactions(Site site) {
        return new Reactions(List.of(GRAPHENE), Map.of(BLOCK, "Nitrogen Fuel Block", POLYMER,
                "Graphene Nanoribbons", 30370, "Fullerite-C50"), Map.of(), site);
    }

    private static Prices prices(Map<Integer, Double> traded, Double blocks) {
        Prices prices = RefiningTest.prices(traded);
        return new Prices(MarketPlace.JITA, blocks == null ? Map.of()
                : Map.of(BLOCK, quote(BLOCK, blocks, 1.0, 1e9, 1e9, 9)), prices.traded(), Instant.EPOCH, false, 0);
    }

    private static Row row(Site site, Prices prices, double volume) {
        return GasReactionService.rows(reactions(site), CATALOG, prices, REFINING,
                new Terms(MarketPrice.TRADED, volume, 0, 0.1)).getFirst();
    }

    private static Site tama() {
        return new Site(TAMA, new Facility(Structure.ATHANOR, List.of(), Security.LOW, 0.01), 0.02,
                Map.of(BLOCK, 100.0, 30370, 1.0));
    }

    @Test
    void theGasIsUsedUpInWholeProportions() {
        Row row = row(tama(), prices(Map.of(POLYMER, 50.0, 30370, 10.0, 62399, 12.0, 30371, 4.0), 90.0), 2_000);

        assertEquals("Graphene Nanoribbons", row.product());
        assertEquals(10, row.runs(), 1e-9, "one run takes 100 of 1 m3 and 50 of 2 m3");
        assertEquals(1_200, row.units(), 1e-9);
        assertEquals(List.of(new Ingredient(30370, "Fullerite-C50", 100), new Ingredient(30371, "Type #30371", 50)),
                row.gases());
        assertEquals(List.of(new Ingredient(BLOCK, "Nitrogen Fuel Block", 5)), row.others());
        assertEquals(Duration.ofHours(3), row.runTime());
    }

    @Test
    void whatIsLeftAfterTheCostsIsComparedWithSellingTheGas() {
        Row row = row(tama(), prices(Map.of(POLYMER, 50.0, 30370, 10.0, 62399, 12.0, 30371, 4.0), 90.0), 2_000);

        assertEquals(1_200 * 50 * 0.9, row.sells().value(), 1e-9);
        assertEquals(10 * 5 * 90, row.othersCost(), 1e-9);
        assertEquals(10 * 600 * (0.02 + 0.01 + 0.04), row.jobFee(), 1e-9);
        double reacted = 54_000 - 4_500 - 420;
        assertEquals(reacted, row.reacted().value(), 1e-9);
        double sold = (1_000 * 12 + 500 * 4) * 0.9;
        assertEquals(sold, row.gasSold().value(), 1e-9, "the first gas brings more compressed");
        assertEquals(reacted - sold, row.difference(), 1e-9);
        assertEquals(reacted / 2_000, row.perCubicMetre(), 1e-9);
        assertNull(row.gasSold().doubt());
    }

    @Test
    void aMissingPriceLeavesTheRestInSight() {
        Row withoutBlocks = row(tama(), prices(Map.of(POLYMER, 50.0, 30370, 10.0, 30371, 4.0), null), 2_000);
        assertNull(withoutBlocks.costs());
        assertNull(withoutBlocks.reacted().value());
        assertNull(withoutBlocks.difference());
        assertNull(withoutBlocks.perCubicMetre());
        assertEquals(54_000, withoutBlocks.sells().value(), 1e-9);

        Row withoutGas = row(tama(), prices(Map.of(POLYMER, 50.0, 30370, 10.0), 90.0), 2_000);
        assertNull(withoutGas.gasSold().value(), "one gas has no price");
        assertNull(withoutGas.difference());
    }

    @Test
    void aPriceThatCantBeTrustedSaysWhichGasItIs() {
        Prices prices = new Prices(MarketPlace.JITA, Map.of(BLOCK, quote(BLOCK, 90.0, 1.0, 1e9, 1e9, 9)),
                Map.of(POLYMER, new Traded(50.0, 1_000, null), 30370, new Traded(10.0, 1, null),
                        30371, new Traded(4.0, 1_000, null)), Instant.EPOCH, false, 0);

        assertEquals("Fullerite-C50: only 30 were bought in the last 30 days",
                row(tama(), prices, 2_000).gasSold().doubt());
    }

    @Test
    void theReactionsAreReadWithTheRefineryOfTheCalculator() {
        settings.set(SettingsDao.INDUSTRY_SYSTEM, "Tama");
        settings.set(SettingsDao.INDUSTRY_REFINERY, "TATARA");
        settings.set(SettingsDao.INDUSTRY_FACILITY_TAX, "1.5");

        Reactions read = service.read(CATALOG);

        assertEquals(List.of(GRAPHENE), read.recipes(), "a recipe that makes nothing is left out");
        assertEquals(Map.of(POLYMER, ItemKind.UNKNOWN), read.kinds());
        assertTrue(read.site().reacts());
        assertEquals(Structure.TATARA, read.site().facility().structure());
        assertEquals(0.015, read.site().facility().taxRate(), 1e-9);
        assertEquals(0.02, read.site().costIndex());
        assertEquals(Set.of(BLOCK, 30370, 62399, 30371, POLYMER), GasReactionService.pricedTypes(read, CATALOG));
    }

    @Test
    void highSecHasNoReactions() {
        when(industryCatalog.findSystem("Jita")).thenReturn(Optional.of(
                new SolarSystem(30000142, "Jita", 0.95, "The Forge")));
        settings.set(SettingsDao.INDUSTRY_SYSTEM, "Jita");
        settings.set(SettingsDao.INDUSTRY_REFINERY, "RAITARU");

        Site site = service.read(CATALOG).site();

        assertFalse(site.reacts());
        assertEquals(Structure.ATHANOR, site.facility().structure(), "a Raitaru can't react");
        assertFalse(Reactions.NONE.site().reacts());
    }
}
