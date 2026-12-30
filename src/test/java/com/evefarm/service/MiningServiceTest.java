package com.evefarm.service;

import com.evefarm.auth.AuthService;
import com.evefarm.auth.OAuthConfig;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.LocationCacheDao;
import com.evefarm.db.dao.MiningLedgerDao;
import com.evefarm.db.dao.TypeCacheDao;
import com.evefarm.esi.IndustryApi;
import com.evefarm.esi.SdeFixture;
import com.evefarm.esi.UniverseApi;
import com.evefarm.esi.dto.MiningLedgerDto;
import com.evefarm.esi.dto.SdeCategoryDto;
import com.evefarm.esi.dto.SdeTypeDto;
import com.evefarm.esi.dto.UniverseNameDto;
import com.evefarm.model.MiningRow;
import com.evefarm.model.Ore;
import com.evefarm.model.OreFixture;
import com.evefarm.model.RefinedMaterial;
import com.evefarm.model.TypeInfo;
import com.evefarm.service.MiningService.Period;
import com.evefarm.service.MiningService.Valuation;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MiningServiceTest {

    private static final int VELDSPAR = 1230;
    private static final int COMPRESSED_VELDSPAR = 28432;
    private static final int TRITANIUM = 34;
    private static final int PYERITE = 35;
    private static final long JITA = 30_000_142L;
    private static final Ore ORE = OreFixture.ore(VELDSPAR, "Veldspar", 462, "Veldspar", 0.1, 100,
            COMPRESSED_VELDSPAR, null, Map.of(TRITANIUM, 400L, PYERITE, 10L));
    private static final Map<Integer, Double> PRICES = Map.of(
            VELDSPAR, 9.99,
            COMPRESSED_VELDSPAR, 11.29,
            TRITANIUM, 4.0,
            PYERITE, 10.0);

    private final IndustryApi mining = mock(IndustryApi.class);

    @Test
    void eachValuationPricesAUnitOfOreItsOwnWay() {
        assertEquals(9.99, MiningService.unitValue(Valuation.ORE, VELDSPAR, ORE, PRICES, 0.9));
        assertEquals(11.29, MiningService.unitValue(Valuation.COMPRESSED, VELDSPAR, ORE, PRICES, 0.9),
                "one unit of ore compresses into one unit of compressed ore");
        assertEquals((400 * 4.0 + 10 * 10.0) * 0.9 / 100, MiningService.unitValue(Valuation.REFINED, VELDSPAR, ORE,
                PRICES, 0.9), 1e-9);
    }

    @Test
    void theOrePriceIsUsedWhenTheOtherValuesAreUnknown() {
        Ore bare = OreFixture.ore(VELDSPAR, "Veldspar", 462, "Veldspar", 0.1, 100, null, null, Map.of());
        assertEquals(9.99, MiningService.unitValue(Valuation.COMPRESSED, VELDSPAR, bare, PRICES, 0.9));
        assertEquals(9.99, MiningService.unitValue(Valuation.REFINED, VELDSPAR, bare, PRICES, 0.9));
        assertEquals(9.99, MiningService.unitValue(Valuation.REFINED, VELDSPAR, null, PRICES, 0.9));
        assertNull(MiningService.unitValue(Valuation.ORE, 999, null, PRICES, 0.9));
    }

    @Test
    void theCompressedOreIsShownOnlyWhenItsPriceIsUsed() {
        assertEquals(COMPRESSED_VELDSPAR, MiningService.compressedType(Valuation.COMPRESSED, ORE, PRICES));
        assertNull(MiningService.compressedType(Valuation.ORE, ORE, PRICES));
        assertNull(MiningService.compressedType(Valuation.REFINED, ORE, PRICES));
        assertNull(MiningService.compressedType(Valuation.COMPRESSED, ORE, Map.of(VELDSPAR, 9.99)),
                "valued as mined, so shown as mined");
        assertNull(MiningService.compressedType(Valuation.COMPRESSED, null, PRICES));
    }

    @Test
    void theMineralsOfARowAddUpToItsRefinedValue() {
        Map<Integer, TypeInfo> types = Map.of(
                TRITANIUM, new TypeInfo(TRITANIUM, "Tritanium", "Mineral", "Material", 0.01),
                PYERITE, new TypeInfo(PYERITE, "Pyerite", "Mineral", "Material", 0.01));
        List<RefinedMaterial> materials = MiningService.refinedMaterials(1_000, ORE, PRICES, 0.9, types::get);

        assertEquals(List.of("Tritanium", "Pyerite"), materials.stream().map(RefinedMaterial::name).toList());
        assertEquals(3_600.0, materials.getFirst().quantity(), 1e-9, "10 portions of 400, at 90%");
        assertEquals(36.0, materials.getFirst().volume(), 1e-9);
        assertEquals(14_400.0, materials.getFirst().value(), 1e-9);
        assertEquals(90.0, materials.get(1).quantity(), 1e-9);
        double total = materials.stream().mapToDouble(RefinedMaterial::value).sum();
        assertEquals(MiningService.unitValue(Valuation.REFINED, VELDSPAR, ORE, PRICES, 0.9) * 1_000, total, 1e-6);
    }

    @Test
    void mineralsWithoutAPriceAreStillListed() {
        Map<Integer, Double> prices = Map.of(TRITANIUM, 4.0);
        assertTrue(MiningService.refines(Valuation.REFINED, ORE, prices));
        assertFalse(MiningService.refines(Valuation.REFINED, ORE, Map.of(VELDSPAR, 9.99)));
        assertFalse(MiningService.refines(Valuation.ORE, ORE, PRICES));

        List<RefinedMaterial> materials = MiningService.refinedMaterials(100, ORE, prices, 1.0,
                typeId -> new TypeInfo(typeId, "Type #" + typeId, null, null, 0));
        assertEquals(2, materials.size());
        assertNull(materials.get(1).value());
    }

    @Test
    void theCompressedFormAndMineralsArePricedToo() {
        assertEquals(Set.of(VELDSPAR, COMPRESSED_VELDSPAR, TRITANIUM, PYERITE),
                MiningService.pricedTypes(Set.of(VELDSPAR), Map.of(VELDSPAR, ORE)));
    }

    @Test
    void oresAreSortedIntoKinds() {
        assertEquals("Ore", MiningService.kind("Veldspar"));
        assertEquals("Moon ore", MiningService.kind("Rare Moon Asteroids"));
        assertEquals("Ice", MiningService.kind("Ice"));
        assertEquals("Gas", MiningService.kind("Harvestable Cloud"));
        assertEquals("Ore", MiningService.kind(null));
    }

    @Test
    void periodsStartOnTheRightDay() {
        LocalDate today = LocalDate.of(2026, 9, 30);
        assertEquals("2026-09-30", Period.TODAY.fromDate(today));
        assertEquals("2026-09-24", Period.WEEK.fromDate(today));
        assertEquals("2026-09-01", Period.MONTH.fromDate(today));
        assertEquals("2026-09-01", Period.THIS_MONTH.fromDate(today));
        assertNull(Period.ALL.fromDate(today));
    }

    @Test
    void whatACharacterMinedIsSavedWithItsNamesAndShownWithEachValue() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        CharacterDao characters = new CharacterDao(database);
        characters.upsert(1, "Malpais Legate", List.of(OAuthConfig.MINING_SCOPE), null);
        UniverseApi universe = mock(UniverseApi.class);
        PriceService prices = mock(PriceService.class);
        SdeFixture sde = new SdeFixture().group(462, "Veldspar", 25, true);
        MiningService service = service(database, universe, sde, prices);
        String today = LocalDate.now(ZoneOffset.UTC).toString();
        String longAgo = LocalDate.now(ZoneOffset.UTC).minusDays(60).toString();
        when(mining.listMiningLedger(1, "token")).thenReturn(List.of(
                new MiningLedgerDto(today, JITA, VELDSPAR, 1_000), new MiningLedgerDto(longAgo, JITA, VELDSPAR, 5)));
        for (int typeId : List.of(VELDSPAR, COMPRESSED_VELDSPAR, TRITANIUM, PYERITE)) {
            sde.type(new SdeTypeDto(typeId, "Item " + typeId, "", 462, true, 0.1), Map.of());
        }
        when(sde.api.category(25)).thenReturn(Optional.of(new SdeCategoryDto(25, "Asteroid")));
        when(universe.resolveNames(List.of(JITA))).thenReturn(List.of(new UniverseNameDto(JITA, "Jita", "system")));
        when(prices.getUnitPrices()).thenReturn(PRICES);

        service.refreshLedgerForCharacter(1);

        verify(prices).ensureFreshPrices(Set.of(VELDSPAR, COMPRESSED_VELDSPAR, TRITANIUM, PYERITE));
        assertEquals(List.of(new MiningRow(1, "Malpais Legate", today, "Jita", "Item 1230", "Ore", 1_000, 100, 9.99,
                VELDSPAR, List.of())), service.getRows(Period.WEEK, Valuation.ORE, 0.9));
        MiningRow compressed = service.getRows(Period.WEEK, Valuation.COMPRESSED, 0.9).getFirst();
        assertEquals(COMPRESSED_VELDSPAR, compressed.iconTypeId());
        assertEquals(11_290, compressed.value(), 1e-6);
        MiningRow refined = service.getRows(Period.WEEK, Valuation.REFINED, 0.9).getFirst();
        assertEquals(VELDSPAR, refined.iconTypeId());
        assertEquals(List.of("Item 34", "Item 35"), refined.materials().stream().map(RefinedMaterial::name).toList());
        assertEquals(List.of(1_000L, 5L), service.getRows(Period.ALL, Valuation.ORE, 0.9).stream()
                .map(MiningRow::quantity).toList());
    }

    @Test
    void aLoginWithoutTheMiningLedgerAsksToBeAddedAgain() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(1, "Malpais Legate", List.of(), null);
        MiningService service = service(database, mock(UniverseApi.class), new SdeFixture(),
                mock(PriceService.class));

        IllegalStateException error = assertThrows(IllegalStateException.class,
                () -> service.refreshLedgerForCharacter(1));

        assertEquals("Add Malpais Legate again (File > Characters... > Add Character...) so Isolated Tech may read its "
                + "mining ledger.", error.getMessage());
        verify(mining, never()).listMiningLedger(anyLong(), any());
    }

    private MiningService service(Database database, UniverseApi universe, SdeFixture sde, PriceService prices) {
        AuthService logins = mock(AuthService.class);
        when(logins.getValidAccessToken(1)).thenReturn("token");
        OreCatalogService ores = mock(OreCatalogService.class);
        when(ores.ores()).thenReturn(Map.of(VELDSPAR, ORE));
        return new MiningService(logins, new CharacterDao(database), mining,
                new TypeNameCacheService(sde.api, new TypeCacheDao(database)),
                new LocationNameCacheService(universe, sde.api, new LocationCacheDao(database)),
                new MiningLedgerDao(database), ores, prices);
    }
}
