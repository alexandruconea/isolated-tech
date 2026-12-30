package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.EncounterDao;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.OfficerDao;
import com.evefarm.db.dao.WalletJournalDao;
import com.evefarm.esi.UniverseApi;
import com.evefarm.model.ItemType;
import com.evefarm.model.JournalEntry;
import com.evefarm.model.JournalPayout;
import com.evefarm.model.NpcType;
import com.evefarm.model.OfficerDrop;
import com.evefarm.model.OfficerSighting;
import com.evefarm.model.ParsedEncounter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalDouble;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class OfficerServiceTest {

    private static final long PILOT = 2_124_165_849L;
    private static final Instant KILLED = Instant.parse("2026-12-27T12:00:00Z");

    private final UniverseApi universe = mock(UniverseApi.class);
    private final CelestialNameService celestials = mock(CelestialNameService.class);
    private final PriceService prices = mock(PriceService.class);
    private final Database database = new Database(":memory:");
    private OfficerService service;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Malpais Legate", List.of(), null);
        NpcCatalogService npcs = mock(NpcCatalogService.class);
        when(npcs.catalog()).thenReturn(NpcCatalog.of(List.of(
                new NpcType(13536, "Estamel Tharchon", 559, "Asteroid Guristas Officer"),
                new NpcType(16037, "Guristas Arrogator", 562, "Asteroid Guristas Frigate"))));
        service = new OfficerService(new EncounterDao(database), new OfficerDao(database),
                new WalletJournalDao(database), new ItemTypeDao(database), npcs, prices, universe,
                celestials);
    }

    @Test
    void payoutReasonListsTypeIdsWithCounts() {
        Map<Integer, Integer> expected = new LinkedHashMap<>();
        expected.put(34155, 1);
        expected.put(16037, 3);
        assertEquals(expected, OfficerService.parseReason("34155: 1,16037: 3"));
        assertEquals(Map.of(), OfficerService.parseReason(null));
    }

    @Test
    void aNumberTooLongToBeReadInAPayoutReasonLeavesOutOnlyItsOwnEntry() {
        assertEquals(Map.of(16037, 3),
                OfficerService.parseReason("34155000000: 1,34155: 10000000000,16037: 3,2147483648: 1"));
    }

    @Test
    void officerModulesAreNamedAfterTheFirstNameOrTheWholeDroneDesignation() {
        assertEquals("Estamel", OfficerService.officerItemPrefix("Estamel Tharchon"));
        assertEquals("Tobias", OfficerService.officerItemPrefix("Tobias Kruzhor"));
        assertEquals("Unit D-34343", OfficerService.officerItemPrefix("Unit D-34343"));
    }

    @Test
    void payoutSystemIsTheLastWordsOfTheDescription() {
        JournalPayout payout = new JournalPayout(Instant.parse("2026-09-23T12:01:30Z"), 9_700_000, "34155: 1",
                "Malpais Legate got bounty prizes for killing pirates in Aurohunen");
        assertEquals("Aurohunen", payout.solarSystem());
    }

    @Test
    void aSightingGetsItsBountyFromTheWalletOnceAndKeepsIt() {
        fight("Estamel Tharchon", KILLED);
        paid(1, KILLED.plusSeconds(600), 1_000_000, "16037: 2");
        paid(2, KILLED.plusSeconds(1_200), 31_000_000, "16037: 1,13536: 1");

        OfficerSighting sighting = service.listSightings().getFirst();
        assertEquals("Asteroid Guristas Officer", sighting.officerGroup());
        assertEquals(31_000_000, sighting.payout().amount(), 1e-6);
        assertEquals("1× Guristas Arrogator, 1× Estamel Tharchon", service.describePayoutNpcs(sighting.payout()));

        new WalletJournalDao(database).saveForCharacter(PILOT, List.of());
        assertEquals(31_000_000, service.listSightings().getFirst().payout().amount(), 1e-6);
    }

    @Test
    void anOfficerThatGotAwayHasNoBounty() {
        fight("Estamel Tharchon", null);
        paid(1, KILLED.plusSeconds(600), 31_000_000, "13536: 1");

        OfficerSighting sighting = service.listSightings().getFirst();

        assertFalse(sighting.killed());
        assertNull(sighting.payout());
    }

    @Test
    void aTypeNobodyKnowsIsShownByItsNumber() {
        assertEquals("3× type #42", service.describePayoutNpcs(new JournalPayout(KILLED, 1, "42: 3", null)));
    }

    @Test
    void theBeltsOfASystemAreAskedForOnce() {
        when(universe.resolveSolarSystemId("Tama")).thenReturn(Optional.of(30_002_813L));
        when(celestials.asteroidBelts(30_002_813L)).thenReturn(Map.of(41L, "Tama II - Asteroid Belt 1", 40L,
                "Tama I - Asteroid Belt 1"));

        List<String> belts = List.of("Tama I - Asteroid Belt 1", "Tama II - Asteroid Belt 1");
        assertEquals(belts, service.listBelts("Tama"));
        assertEquals(belts, service.listBelts("Tama"));

        verify(universe, times(1)).resolveSolarSystemId("Tama");
        assertEquals(List.of(), service.listBelts("Nowhere"));
        assertEquals(List.of(), service.listBelts(" "));
        assertEquals(List.of(), service.listBelts(null));
    }

    @Test
    void theBeltsAreInTheOrderOfTheirPlanetsAndNumbers() {
        List<String> ordered = List.of("Hek II (Old) - Asteroid Belt 1", "Hek Prime - Asteroid Belt 1",
                "Hek V - Asteroid Belt 1", "Hek V - Asteroid Belt 2", "Hek V - Asteroid Belt 10",
                "Hek IX - Asteroid Belt 1", "Hek IX - Asteroid Belt 2");
        List<Long> ids = List.of(20L, 30L, 52L, 51L, 50L, 91L, 90L);
        when(universe.resolveSolarSystemId("Hek")).thenReturn(Optional.of(30_002_053L));
        when(celestials.asteroidBelts(30_002_053L)).thenReturn(IntStream.range(0, ids.size()).boxed()
                .collect(Collectors.toMap(ids::get, ordered::get)));

        assertEquals(ordered, service.listBelts("Hek"));
    }

    @Test
    void whatAnOfficerDroppedIsKeptWithItsBeltAndNotes() {
        fight("Estamel Tharchon", KILLED);
        ItemType shield = new ItemType(14045, "Estamel's Modified Shield Extender", true);
        ItemType ammo = new ItemType(200, "Scourge Rocket", false);
        new ItemTypeDao(database).replaceAll(List.of(shield, ammo));
        OfficerSighting sighting = service.listSightings().getFirst();

        service.addDrop(sighting, ammo, 100, 10);
        service.addDrop(sighting, shield, 1, 900_000_000);
        service.saveDetails(sighting, " Tama I - Asteroid Belt 1 ", "  ");

        assertEquals(List.of("Estamel's Modified Shield Extender", "Scourge Rocket"),
                service.listDrops(sighting).stream().map(OfficerDrop::typeName).toList(), "the dearest first");
        OfficerSighting saved = service.listSightings().getFirst();
        assertEquals(900_001_000, saved.dropValue(), 1e-6);
        assertEquals("Tama I - Asteroid Belt 1", saved.belt());
        assertNull(saved.notes());
        service.removeDrop(service.listDrops(sighting).getFirst());
        assertEquals(List.of(ammo), service.listDrops(sighting).stream()
                .map(drop -> new ItemType(drop.typeId(), drop.typeName(), false)).toList());
    }

    @Test
    void theItemsOfAnOfficerAreSuggestedFirst() {
        ItemType shield = new ItemType(14045, "Estamel's Modified Shield Extender", true);
        ItemType other = new ItemType(14046, "Vepas's Modified Shield Extender", true);
        new ItemTypeDao(database).replaceAll(List.of(shield, other, new ItemType(3841, "Shield Extender", false)));

        assertEquals(List.of(shield), service.suggestedDrops("Estamel Tharchon"));
        assertEquals(List.of(shield, other), service.suggestedDrops("Somebody New"), "every officer item");
        assertEquals(3, service.searchItems(" shield ").size());
    }

    @Test
    void aPriceThatCannotBeRefreshedIsTheOneFromBefore() {
        doThrow(new IllegalStateException("no key")).when(prices).ensureFreshPrices(any());
        when(prices.getUnitPrice(14045)).thenReturn(OptionalDouble.of(900));
        when(prices.getUnitPrice(1)).thenReturn(OptionalDouble.of(0));

        assertEquals(OptionalDouble.of(900), service.currentPrice(14045));
        assertEquals(OptionalDouble.empty(), service.currentPrice(1));
    }

    private void fight(String officer, Instant killedAt) {
        Instant seen = KILLED.minusSeconds(120);
        new EncounterDao(database).replaceForLogFile(PILOT, "20261227_120000_1.txt", List.of(new ParsedEncounter(seen,
                KILLED, "Tama", List.of(new ParsedEncounter.Npc(officer, seen, KILLED, killedAt == null ? 0 : 1, 0,
                killedAt, 5_000, 100)))));
    }

    private void paid(long entryId, Instant at, double amount, String reason) {
        new WalletJournalDao(database).saveForCharacter(PILOT, List.of(new JournalEntry(entryId, at.toString(),
                "bounty_prizes", amount, amount, "Malpais Legate got bounty prizes for killing pirates in Tama", reason,
                null, null, 0, null)));
    }
}
