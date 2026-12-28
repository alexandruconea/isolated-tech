package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarSystem;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.MarketPriceService.Traded;
import com.evefarm.service.PlanetAnalysis.Chosen;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlanService.Situation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static com.evefarm.service.PlanetPlanService.COMMAND_CENTER_UPGRADES;
import static com.evefarm.service.PlanetPlanService.INTERPLANETARY_CONSOLIDATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetAnalysisTest {

    private static final long TAMA = 30_002_813L;
    private static final long PERIMETER = 30_000_144L;
    private static final long OKAKUOLA = 20_000_412L;
    private static final long KIMOTORO = 20_000_020L;
    private static final long PILOT = 1L;
    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");
    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final int WATER = PlanetFixtures.typeId(CATALOG, "Water");
    private static final int COOLANT = PlanetFixtures.typeId(CATALOG, "Coolant");
    private static final StarMap MAP = new StarMap(List.of(
            new StarSystem(TAMA, "Tama", 0.3, OKAKUOLA, "Okakuola", 1, "Black Rise", 0, 0, 0, 0, 0),
            new StarSystem(PERIMETER, "Perimeter", 0.95, KIMOTORO, "Kimotoro", 2, "The Forge", 0, 0, 0, 0, 0)),
            List.of(), List.of());

    private final Database database = new Database(":memory:");
    private PlanetPlanService service;
    private Situation situation;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(database);
        CharacterService characters = mock(CharacterService.class);
        when(characters.listCharactersMainFirst())
                .thenReturn(List.of(new EveCharacter(PILOT, "Pilot", List.of(), NOON)));
        CharacterSkillDao skills = mock(CharacterSkillDao.class);
        when(skills.activeLevels()).thenReturn(Map.of(PILOT,
                Map.of(INTERPLANETARY_CONSOLIDATION, 5, COMMAND_CENTER_UPGRADES, 5)));
        PlanetCatalogService catalog = mock(PlanetCatalogService.class);
        when(catalog.catalog()).thenReturn(CATALOG);
        StarMapService starMap = mock(StarMapService.class);
        when(starMap.saved()).thenReturn(MAP);
        service = new PlanetPlanService(new SettingsDao(database), characters, skills, mock(PlanetaryService.class),
                catalog, starMap);
        situation = service.situation();
    }

    @AfterEach
    void close() {
        database.close();
    }

    private static PlanetPlanSetup at(long constellationId) {
        return PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.CONSTELLATION, constellationId, "", ""), 0);
    }

    private Selling selling(double soldPerDay) {
        Map<Integer, Traded> traded = Arrays.stream(PlanetTier.values()).map(situation.chains()::items)
                .flatMap(Collection::stream).collect(Collectors.toMap(item -> item.typeId(),
                        item -> new Traded(100.0 * (item.typeId() == COOLANT ? 90 : 1), soldPerDay, 0.0)));
        return new Selling(new Prices(MarketPlace.JITA, Map.of(), traded, NOON, false, 0), MarketPrice.TRADED, 0);
    }

    private PlanetAnalysis analysis(PlanetPlanSetup setup, Selling selling) {
        return service.analysis(situation, setup, selling).orElseThrow();
    }

    private static PlanetOption of(int typeId, List<PlanetOption> options) {
        return options.stream().filter(option -> option.item().typeId() == typeId).findFirst().orElseThrow();
    }

    @Test
    void everyProductIsWorkedOutForThePlace() {
        List<PlanetOption> options = analysis(at(OKAKUOLA), selling(1e9)).options();
        Set<PlanetType> types = PlanetAtlas.planetsOf(TAMA).stream().map(Planet::type).collect(Collectors.toSet());

        assertEquals(68, options.size());
        for (PlanetOption option : options) {
            boolean here = situation.chains().raws(option.item().typeId()).stream()
                    .allMatch(raw -> types.stream().anyMatch(type -> type.has(raw)));
            assertEquals(here, option.isAllHere(), option.item().name());
        }
        assertEquals(PlanetTier.P2, of(COOLANT, options).tier());
        assertNull(of(COOLANT, options).doubt());
    }

    @Test
    void whatAColonyBringsAndWhenItPaysBackIsWorkedOut() {
        PlanetOption coolant = of(COOLANT, analysis(at(OKAKUOLA), selling(1e6)).options());
        double profit = coolant.plan().money().profit();

        assertTrue(profit > 0);
        assertEquals(profit / coolant.plan().colonies().size(), coolant.profitPerColony(), 1e-6);
        assertEquals(coolant.plan().money().setup() / profit, coolant.daysToPayBack(), 1e-9);
        assertEquals(coolant.plan().perDay() / 1e6, coolant.shareOfMarket(), 1e-12);
        assertEquals(9_000.0, coolant.price());
    }

    @Test
    void withoutPricesOnlyTheAmountsAreKnown() {
        PlanetOption coolant = of(COOLANT, analysis(at(OKAKUOLA),
                new Selling(Prices.NONE, MarketPrice.TRADED, 0)).options());

        assertTrue(coolant.plan().isPossible());
        assertNull(coolant.profitPerColony());
        assertNull(coolant.daysToPayBack());
        assertNull(coolant.shareOfMarket());
        assertNull(coolant.price());
    }

    @Test
    void moreThanTheMarketBuysIsDoubted() {
        PlanetOption coolant = of(COOLANT, analysis(at(OKAKUOLA), selling(1)).options());

        assertNotNull(coolant.doubt());
        assertTrue(coolant.doubt().startsWith("Only 30 were bought"), coolant.doubt());
    }

    @Test
    void theChosenProductIsPlannedForAsManyAsWanted() {
        assertEquals(Optional.empty(), analysis(at(OKAKUOLA), selling(1e9)).chosen());
        assertEquals(Optional.empty(), analysis(at(OKAKUOLA).making(1, null), selling(1e9)).chosen());

        Chosen most = analysis(at(OKAKUOLA).making(COOLANT, null), selling(1e9)).chosen().orElseThrow();
        Chosen few = analysis(at(OKAKUOLA).making(COOLANT, 24.0), selling(1e9)).chosen().orElseThrow();

        assertTrue(most.option().plan().perDay() > 24);
        assertEquals(24, few.option().plan().perDay(), 1e-6);
        assertTrue(few.option().plan().colonies().size() < most.option().plan().colonies().size());
        assertFalse(most.advice().isEmpty());
        assertEquals(List.of(), most.nearest());
    }

    @Test
    void everyConstellationIsPlannedForTheSameProduct() {
        Map<Long, PlanetPlan> everywhere = service.everywhere(situation, at(OKAKUOLA).making(WATER, null),
                selling(1e9));

        assertEquals(Set.of(OKAKUOLA, KIMOTORO), everywhere.keySet());
        assertTrue(everywhere.values().stream().allMatch(plan -> plan.isPossible() && plan.typeId() == WATER));
        assertTrue(everywhere.get(OKAKUOLA).perHour() > everywhere.get(KIMOTORO).perHour(),
                "low-sec planets give more than high-sec ones");
    }
}
