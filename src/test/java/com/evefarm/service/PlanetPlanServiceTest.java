package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterSkillDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.CommandCenter;
import com.evefarm.model.EveCharacter;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.StarMap;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarSystem;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Extraction;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.evefarm.service.PlanetPlanService.COMMAND_CENTER_UPGRADES;
import static com.evefarm.service.PlanetPlanService.CUSTOMS_CODE_EXPERTISE;
import static com.evefarm.service.PlanetPlanService.INTERPLANETARY_CONSOLIDATION;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetPlanServiceTest {

    private static final long TAMA = 30_002_813L;
    private static final long EXPERT = 1L;
    private static final long NOVICE = 2L;
    private static final long NEWCOMER = 3L;
    private static final Instant NOON = Instant.parse("2026-12-20T12:00:00Z");
    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final int WATER = PlanetFixtures.typeId(CATALOG, "Water");
    private static final int COOLANT = PlanetFixtures.typeId(CATALOG, "Coolant");
    private static final StarMap MAP = new StarMap(List.of(new StarSystem(TAMA, "Tama", 0.3, 20_000_412L,
            "Okakuola", 1, "Black Rise", 0, 0, 0, 0, 0)), List.of(), List.of());

    private final Database database = new Database(":memory:");
    private SettingsDao settings;
    private final CharacterSkillDao skills = mock(CharacterSkillDao.class);
    private final PlanetaryService planetary = mock(PlanetaryService.class);
    private PlanetPlanService service;

    @BeforeEach
    void setUp() {
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        CharacterService characters = mock(CharacterService.class);
        when(characters.listCharactersMainFirst()).thenReturn(List.of(character(EXPERT, "Expert"),
                character(NOVICE, "Novice"), character(NEWCOMER, "Newcomer")));
        when(skills.activeLevels()).thenReturn(Map.of(
                EXPERT, Map.of(INTERPLANETARY_CONSOLIDATION, 5, COMMAND_CENTER_UPGRADES, 5, CUSTOMS_CODE_EXPERTISE, 3),
                NOVICE, Map.of(INTERPLANETARY_CONSOLIDATION, 1, COMMAND_CENTER_UPGRADES, 2)));
        PlanetCatalogService catalog = mock(PlanetCatalogService.class);
        when(catalog.catalog()).thenReturn(CATALOG);
        StarMapService starMap = mock(StarMapService.class);
        when(starMap.saved()).thenReturn(MAP);
        service = new PlanetPlanService(settings, characters, skills, planetary, catalog, starMap);
    }

    @AfterEach
    void close() {
        database.close();
    }

    private static EveCharacter character(long id, String name) {
        return new EveCharacter(id, name, List.of(), NOON);
    }

    private static PlanetColony colony(long characterId, String planetName, String type, PlanetPin... pins) {
        return new PlanetColony(characterId, "Pilot", 40L, planetName, type, TAMA, "Tama", 0.3, 5, NOON,
                List.of(pins), List.of());
    }

    private static PlanetPin extractor(int perCycle, int heads, Duration program) {
        return new PlanetPin(7, 2848, Map.of(), NOON, NOON.plus(program), null, null,
                new PlanetPin.Program(1800, 2268, perCycle, heads));
    }

    @Test
    void theSetupIsKeptBetweenStarts() {
        assertEquals(PlanetPlanSetup.USUAL, service.setup());
        PlanetPlanSetup setup = PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.SYSTEM, TAMA, "Tama", ""), 2)
                .making(COOLANT, 500.0).worked(PlanetTier.P1, 7, 0.1).extracting(Space.LOW, 1_800.0)
                .with(Set.of(NOVICE), 2, true).leavingOut(5L, true).buying(WATER, true);

        service.save(setup);

        assertEquals(setup, service.setup());
        assertEquals(Set.of(), setup.leavingOut(5L, false).buying(WATER, false).bought());
        assertEquals(Map.of(), setup.extracting(Space.LOW, null).perHead());
    }

    @Test
    void aSetupThatCantBeReadIsForgotten() {
        settings.set(SettingsDao.PLANET_PLAN, "{\"visitDays\": \"soon\"}");
        assertEquals(PlanetPlanSetup.USUAL, service.setup());
        settings.set(SettingsDao.PLANET_PLAN, "null");
        assertEquals(PlanetPlanSetup.USUAL, service.setup());

        settings.set(SettingsDao.PLANET_PLAN, "{\"visitDays\": 4, \"madeUp\": 1}");
        assertEquals(4, service.setup().visitDays());
        assertEquals(Set.of(), service.setup().bought());
    }

    @Test
    void theSkillsAndTheColoniesSayHowManyColoniesAreFree() {
        when(planetary.colonies()).thenReturn(List.of(colony(EXPERT, "Tama IV", "gas"),
                colony(EXPERT, null, "lava")));

        List<Candidate> candidates = service.situation().candidates();

        Candidate expert = candidates.getFirst();
        assertEquals(6, expert.mostColonies());
        assertEquals(4, expert.freeColonies(false));
        assertEquals(6, expert.freeColonies(true));
        assertTrue(expert.planets().contains(PlanetAtlas.planetsOf(TAMA).stream()
                .filter(planet -> planet.number() == 4).findFirst().orElseThrow()));
        assertEquals(2, candidates.get(1).freeColonies(false));
        assertFalse(candidates.get(2).canColonise());
    }

    @Test
    void aColonyIsFoundByItsNameOrByItsTypeWhenThereIsOnlyOne() {
        List<Planet> planets = PlanetAtlas.planetsOf(TAMA);
        Planet only = planets.stream().filter(planet -> planets.stream()
                .filter(other -> other.type() == planet.type()).count() == 1).findFirst().orElseThrow();

        assertEquals(only, PlanetPlanService.planet(colony(EXPERT, null, only.type().toString().toLowerCase())));
        assertEquals(planets.getFirst(), PlanetPlanService.planet(colony(EXPERT, "Tama I", "whatever")));
        assertEquals(null, PlanetPlanService.planet(colony(EXPERT, "", "unheard of")));
    }

    @Test
    void theExtractorsYouHaveSayWhatAHeadExtracts() {
        when(planetary.colonies()).thenReturn(List.of(colony(EXPERT, "Tama IV", "gas",
                extractor(4_000, 5, Duration.ofDays(1)), extractor(4_000, 5, Duration.ofDays(1)),
                extractor(4_000, 0, Duration.ofDays(1)))));

        Situation situation = service.situation();

        Extraction low = situation.extraction(Space.LOW);
        assertEquals(2, low.extractors());
        assertTrue(low.isMeasured());
        assertTrue(low.perHead() > 2_000 && low.perHead() < 3_000, () -> "Not " + low.perHead());
        assertFalse(situation.extraction(Space.NULL).isMeasured());
        assertEquals(3_500, situation.perHead(Space.NULL, PlanetPlanSetup.USUAL));
        assertEquals(99, situation.perHead(Space.LOW, PlanetPlanSetup.USUAL.extracting(Space.LOW, 99.0)));
    }

    @Test
    void aLongProgramIsCountedAsIfItRanForADay() {
        double day = PlanetPlanService.perHead(extractor(4_000, 5, Duration.ofDays(1)));
        double week = PlanetPlanService.perHead(extractor(4_000, 5, Duration.ofDays(7)));

        assertEquals(day, week, day * 0.1);
        assertEquals(0, PlanetPlanService.perHead(extractor(4_000, 5, Duration.ZERO)));
    }

    @Test
    void onlyCharactersWhoCanAndMayPlanAreCounted() {
        Situation situation = service.situation();

        assertEquals(List.of("Expert", "Novice"), names(situation, PlanetPlanSetup.USUAL));
        assertEquals(List.of("Novice", "New character 1"),
                names(situation, PlanetPlanSetup.USUAL.with(Set.of(EXPERT), 1, false)));
        assertEquals(CommandCenter.LEVEL_2,
                service.colonists(situation, PlanetPlanSetup.USUAL).get(1).commandCenter());
    }

    @Test
    void withNobodyWhoCanTheAnalysisCountsANewCharacter() {
        List<Colonist> colonists = service.colonists(service.situation(),
                PlanetPlanSetup.USUAL.with(Set.of(EXPERT, NOVICE), 0, false));

        assertEquals(List.of("New character 1"), colonists.stream().map(Colonist::name).toList());
        assertTrue(colonists.getFirst().isExtra());
    }

    private List<String> names(Situation situation, PlanetPlanSetup setup) {
        return service.colonists(situation, setup).stream().map(Colonist::name).toList();
    }

    @Test
    void theAreaIsTheChosenPlaceWithoutWhatWasLeftOut() {
        assertEquals(Optional.empty(), service.area(PlanetPlanSetup.USUAL));
        PlanetPlanSetup setup = PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.CONSTELLATION, 20_000_412L, "", ""), 0);
        Area area = service.area(setup).orElseThrow();
        Situation situation = service.situation();

        assertEquals("Tama", area.systems().getFirst().name());
        assertTrue(service.planner(situation, area, setup, new Market(Map.of(), 0)).most(WATER).isPossible());
        assertFalse(service.planner(situation, area, setup.leavingOut(TAMA, true), new Market(Map.of(), 0))
                .most(WATER).isPossible());
    }

    @Test
    void whenNoPlaceIsChosenItIsWhereTheColoniesAre() {
        assertEquals(PlanetPlanSetup.USUAL, service.placed(PlanetPlanSetup.USUAL, service.situation()));

        when(planetary.colonies()).thenReturn(List.of(colony(EXPERT, "Tama IV", "gas")));
        Situation situation = service.situation();
        PlanetPlanSetup placed = service.placed(PlanetPlanSetup.USUAL, situation);

        assertEquals(Optional.of("Okakuola"), service.place(placed).map(StarMap.Place::name));
        assertEquals(0, placed.jumpsAround());
        PlanetPlanSetup chosen = PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.SYSTEM, TAMA, "Tama", ""), 2);
        assertEquals(chosen, service.placed(chosen, situation));
    }

    @Test
    void thePlanetsThereAreThoseOfTheSystemsInUse() {
        PlanetPlanSetup setup = PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.SYSTEM, TAMA, "Tama", ""), 0);

        assertEquals(Optional.empty(), service.planetsThere(PlanetPlanSetup.USUAL));
        PlanetsThere there = service.planetsThere(setup).orElseThrow();
        assertEquals(PlanetAtlas.planetsOf(TAMA).size(),
                there.planets().values().stream().mapToInt(List::size).sum());
        assertEquals(Map.of(), service.planetsThere(setup.leavingOut(TAMA, true)).orElseThrow().planets());
    }

    @Test
    void theAdviceSaysWhatWouldBringMore() {
        PlanetPlanSetup setup = PlanetPlanSetup.USUAL.in(new StarMap.Place(Kind.SYSTEM, TAMA, "", ""), 0)
                .with(Set.of(EXPERT), 0, false);
        Situation situation = service.situation();
        Area area = service.area(setup).orElseThrow();
        Market market = new Market(Map.of(COOLANT, 9_000.0, WATER, 1.0,
                PlanetFixtures.typeId(CATALOG, "Electrolytes"), 1.0), 0);
        PlanetPlan plan = service.planner(situation, area, setup, market).most(COOLANT);

        List<PlanetAdvisor.Advice> advice = new PlanetAdvisor(service, situation, area, setup, market).advice(plan);

        assertTrue(advice.stream().map(PlanetAdvisor.Advice::change)
                .anyMatch(new PlanetAdvisor.Training("Novice", COMMAND_CENTER_UPGRADES, 3)::equals), advice::toString);
        assertTrue(advice.stream().map(PlanetAdvisor.Advice::change)
                .anyMatch(new PlanetAdvisor.Buying(WATER)::equals), advice::toString);
        assertTrue(advice.stream().map(PlanetAdvisor.Advice::change)
                .anyMatch(PlanetAdvisor.OneMoreCharacter.class::isInstance), advice::toString);
        assertTrue(advice.stream().allMatch(it -> it.share() >= 0.02 && it.iskPerDay() > 0));
        assertEquals(advice.stream().map(PlanetAdvisor.Advice::share).sorted((a, b) -> Double.compare(b, a)).toList(),
                advice.stream().map(PlanetAdvisor.Advice::share).toList());
        assertEquals(List.of(), new PlanetAdvisor(service, situation, area, setup, market).nearest(plan));
    }
}
