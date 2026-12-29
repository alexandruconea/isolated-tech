package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.Planet;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetSystem;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.model.StarMap.Kind;
import com.evefarm.model.StarMap.Place;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlan.Colonist;
import com.evefarm.service.PlanetPlanService.Candidate;
import com.evefarm.service.PlanetPlanService.Extraction;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.service.PlanetPlanner.Area;
import com.evefarm.service.PlanetPlanner.Market;
import com.evefarm.service.PlanetTemplateFolder.Stored;
import com.evefarm.service.PlanetTemplateOption.Spot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static com.evefarm.service.PlanetFixtures.ELECTROLYTES;
import static com.evefarm.service.PlanetTemplateFixtures.CHAINS;
import static com.evefarm.service.PlanetTemplateFixtures.stored;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class PlanetTemplateServiceTest {

    private static final int WATER = PlanetFixtures.WATER;
    private static final int COOLANT = PlanetFixtures.COOLANT;
    private static final long TAMA = 30_002_813L;
    private static final Planet SMALL = new Planet(TAMA, 1, PlanetType.BARREN, 3_000);
    private static final Planet HUGE = new Planet(TAMA, 2, PlanetType.GAS, 110_000);
    private static final Planet LAVA = new Planet(TAMA, 3, PlanetType.LAVA, 2_000);
    private static final Planet TAKEN = new Planet(TAMA, 4, PlanetType.BARREN, 2_500);
    private static final Stored FACTORY = stored("Coolant.json", PlanetTemplateFixtures.COOLANT);
    private static final Stored MINER = stored("Water.json", PlanetTemplateFixtures.WATER);
    private static final Situation SITUATION = new Situation(CHAINS, List.of(
            new Candidate(1, "Expert", 5, 5, 0, 1, Set.of(TAKEN)), new Candidate(2, "Novice", 1, 2, 0, 0, Set.of()),
            new Candidate(4, "Beginner", 0, 1, 0, 0, Set.of()),
            new Candidate(3, "Newcomer", 0, 0, 0, 0, Set.of())),
            Map.of(Space.LOW, new Extraction(500, 1), Space.HIGH, new Extraction(500, 1)));
    // visited each day and without an owner's tax, so a day is a day
    private static final PlanetPlanSetup SETUP = PlanetPlanSetup.USUAL
            .in(new Place(Kind.SYSTEM, TAMA, "Tama", ""), 0).worked(PlanetTier.P1, 1, 0);

    private final PlanetPlanService plans = mock(PlanetPlanService.class);
    private final PlanetTemplateService service = new PlanetTemplateService(null, plans);
    private final Map<Integer, Double> prices = new HashMap<>(Map.of(WATER, 500.0, ELECTROLYTES, 600.0,
            COOLANT, 10_000.0));
    private final Selling selling = mock(Selling.class);

    @BeforeEach
    void setUp() {
        there(Space.LOW, false);
        when(selling.market(any())).thenAnswer(call -> new Market(prices, 0.1));
    }

    private void there(Space space, boolean closed) {
        when(plans.area(any())).thenReturn(Optional.of(new Area(List.of(new PlanetSystem(TAMA, "Tama", "0.3", space,
                "Okakuola", "Black Rise", closed, List.of(SMALL, HUGE, LAVA, TAKEN))), new int[1][1])));
    }

    private static Colonist builder(String name) {
        return PlanetTemplateService.builders(SITUATION).stream().filter(builder -> builder.name().equals(name))
                .findFirst().orElseThrow();
    }

    private PlanetTemplateOption option(Stored template, String builder) {
        return PlanetTemplateService.options(List.of(template),
                service.fitting(SITUATION, SETUP, selling, builder(builder))).getFirst();
    }

    private static List<Planet> planets(PlanetTemplateOption option) {
        return option.spots().stream().map(Spot::planet).toList();
    }

    @Test
    void thoseWhoCanBuildAreListedAndSomeoneNew() {
        assertEquals(List.of("Expert", "Novice", "Beginner", "New character"),
                PlanetTemplateService.builders(SITUATION).stream().map(Colonist::name).toList());
        assertEquals(CommandCenter.LEVEL_5, builder("New character").commandCenter());
        assertTrue(builder("New character").isExtra());
    }

    @Test
    void anotherColonyOnTheSamePlanetComesLast() {
        PlanetTemplateOption water = option(MINER, "Expert");

        assertEquals(List.of(SMALL, HUGE, TAKEN), planets(water), "a lava planet has no water");
        assertEquals(List.of("Expert"), water.spots().getLast().colonies());
        assertTrue(water.spots().getLast().taken());
        assertEquals("Tama I", water.best().orElseThrow().name());
        assertEquals(List.of(TAKEN, SMALL, HUGE), planets(option(MINER, "New character")), "the smaller first");
    }

    @Test
    void whatItBringsInADay() {
        Spot spot = option(FACTORY, "Expert").best().orElseThrow();

        assertEquals(1, spot.share());
        assertEquals(240 * 10_000 * 0.9, spot.money().sales(), 1e-6);
        assertEquals(240 * 8 * (500 + 600), spot.money().purchases(), 1e-6);
        assertEquals(0, spot.money().customs());
        assertEquals(240 * 9_000 - 240 * 8 * 1_100, spot.money().profit(), 1e-6);
        assertEquals(240, spot.perDay(spot.flow().takenAway().get(COOLANT)));
    }

    @Test
    void customsAreMoreInHighSecurity() {
        there(Space.HIGH, false);

        double customs = option(FACTORY, "New character").best().orElseThrow().money().customs();

        double taxed = 240 * PlanetTier.P2.customsValue() + 0.5 * 240 * 16 * PlanetTier.P1.customsValue();
        assertEquals(0.1 * taxed, customs, 1e-6);
    }

    @Test
    void withoutAPriceThereIsNoProfit() {
        prices.remove(ELECTROLYTES);

        assertNull(option(FACTORY, "Expert").best().orElseThrow().money().profit());
        assertEquals(60 * 24 * 500 * 0.9, option(MINER, "Expert").best().orElseThrow().money().profit(), 1e-6);
    }

    @Test
    void visitedLessOftenItWaits() {
        PlanetTemplateOption week = PlanetTemplateService.options(List.of(FACTORY), service.fitting(SITUATION,
                SETUP.worked(PlanetTier.P1, 28, 0), selling, builder("Expert"))).getFirst();

        Spot spot = week.best().orElseThrow();
        assertEquals(week.most().hours() / (28 * 24), spot.share(), 1e-9);
        assertEquals(240 * spot.share(), spot.perDay(10), 1e-9);
    }

    @Test
    void aSmallerCommandCenterGetsFewerHeads() {
        PlanetTemplateOption water = option(MINER, "Novice");
        Spot small = water.best().orElseThrow();

        assertTrue(small.heads() < 18 && small.heads() >= 2, small::toString);
        assertTrue(small.power() <= CommandCenter.LEVEL_2.power() && small.cpu() <= CommandCenter.LEVEL_2.cpu());
        assertEquals(List.of(TAKEN, SMALL, HUGE), planets(water));
        assertTrue(water.spots().getLast().heads() < small.heads(), "the links are longer on the huge one");
        assertEquals(3, water.fitting());
    }

    @Test
    void whatDoesNotFitIsListedAllTheSame() {
        PlanetTemplateOption water = option(MINER, "Beginner");

        assertEquals(3, water.spots().size());
        assertEquals(0, water.fitting());
        assertEquals(Optional.empty(), water.best());
        assertEquals(18, water.spots().getFirst().heads(), "what it would need");
        assertTrue(water.spots().getFirst().power() > CommandCenter.LEVEL_1.power());
    }

    @Test
    void aFittedCopySaysForWhomItIs() {
        Spot small = option(MINER, "Novice").best().orElseThrow();
        assertFalse(PlanetTemplateService.isReadyFor(MINER, small, builder("Novice")));

        Stored fitted = PlanetTemplateService.fitted(MINER, small, builder("Novice"));

        assertEquals("Water - Level II, " + small.heads() + " heads.json", fitted.fileName());
        assertEquals("Water - Level II, " + small.heads() + " heads", fitted.template().comment());
        assertEquals(2, fitted.template().commandCenterLevel());
        assertEquals(small.heads(), fitted.template().heads());
        assertTrue(PlanetTemplateService.isReadyFor(fitted, option(fitted, "Novice").best().orElseThrow(),
                builder("Novice")));

        Spot factory = option(FACTORY, "Novice").best().orElseThrow();
        assertEquals("Coolant - Level II.json", PlanetTemplateService.fitted(FACTORY, factory, builder("Novice"))
                .fileName());
        assertTrue(PlanetTemplateService.isReadyFor(FACTORY, factory, builder("Expert")));
    }

    @Test
    void aTemplateSavedForLessThanItTakesIsNotReady() {
        Stored low = stored("Low.json", PlanetTemplateFixtures.WATER.replace("\"CmdCtrLv\": 5", "\"CmdCtrLv\": 1"));

        assertFalse(PlanetTemplateService.isReadyFor(low, option(low, "Expert").best().orElseThrow(),
                builder("Expert")));
    }

    @Test
    void withoutAPlaceOrInAClosedSystemThereAreNoPlanets() {
        there(Space.LOW, true);
        assertEquals(List.of(), option(MINER, "Expert").spots());

        when(plans.area(any())).thenReturn(Optional.empty());
        PlanetTemplateOption nowhere = option(MINER, "Expert");
        assertEquals(List.of(), nowhere.spots());
        assertEquals(Optional.empty(), nowhere.best());
        assertEquals(Map.of(WATER, 80.0), nowhere.most().takenAway());
    }
}
