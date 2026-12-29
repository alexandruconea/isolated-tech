package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetTemplateWork.Flaw;
import com.evefarm.service.PlanetTemplateWork.Flow;
import com.evefarm.service.PlanetTemplateWork.Problem;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.service.PlanetFixtures.AQUEOUS_LIQUIDS;
import static com.evefarm.service.PlanetFixtures.ELECTROLYTES;
import static com.evefarm.service.PlanetTemplateFixtures.CATALOG;
import static com.evefarm.service.PlanetTemplateFixtures.GAP;
import static com.evefarm.service.PlanetTemplateFixtures.work;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetTemplateWorkTest {

    private static final int WATER = PlanetFixtures.WATER;
    private static final int COOLANT = PlanetFixtures.COOLANT;
    private static final List<Integer> THERE = PlanetType.BARREN.resources();

    private final PlanetTemplateWork factory = work(PlanetTemplateFixtures.COOLANT);
    private final PlanetTemplateWork miner = work(PlanetTemplateFixtures.WATER);

    @Test
    void theBuildingsAreRecognised() {
        assertEquals(Map.of(PlanetBuilding.EXTRACTOR, 2, PlanetBuilding.STORAGE, 1, PlanetBuilding.BASIC_FACTORY, 2,
                PlanetBuilding.LAUNCHPAD, 1), miner.counts());
        assertEquals(PlanetBuilding.ADVANCED_FACTORY, factory.kind(0));
        assertEquals(PlanetBuilding.LAUNCHPAD, factory.kind(2));
        assertEquals(Map.of(AQUEOUS_LIQUIDS, 18), miner.heads());
        assertEquals(Map.of(COOLANT, 2), factory.factories());
        assertTrue(miner.extracts());
        assertFalse(factory.extracts());
    }

    @Test
    void anHourOfAFactory() {
        Flow most = factory.most();

        assertEquals(Map.of(COOLANT, 10.0), most.takenAway());
        assertEquals(Map.of(ELECTROLYTES, 80.0, WATER, 80.0), most.brought());
        double brought = 160 * CATALOG.item(WATER).volume();
        assertEquals(10_000 / brought, most.hours(), 1e-9);
        assertEquals(1, most.share(100));
        assertEquals(most.hours() / 1_000, most.share(1_000), 1e-9);
    }

    @Test
    void extractorsAreWorthWhatTheyBring() {
        assertEquals(Map.of(WATER, 80.0), miner.most().takenAway());
        assertEquals(Map.of(), miner.most().brought());

        // 18 heads bring 9,000 of the 12,000 units the two factories can take in an hour
        assertEquals(60, miner.flow(500, 18, THERE).takenAway().get(WATER), 1e-9);
        assertEquals(30, miner.flow(500, 9, THERE).takenAway().get(WATER), 1e-9);
        assertEquals(80, miner.flow(5_000, 18, THERE).takenAway().get(WATER), 1e-9);
        assertEquals(Map.of(), miner.flow(0, 18, THERE).takenAway());
        assertEquals(Double.POSITIVE_INFINITY, miner.flow(0, 18, THERE).hours());
        assertEquals(Map.of(), miner.flow(500, 18, PlanetType.PLASMA.resources()).takenAway(), "none there");
    }

    @Test
    void whatIsMadeAndUsedInTheColonyIsNeitherBroughtNorTakenAway() {
        String both = """
                {"P": [{"T": 2848, "La": 1, "Lo": 0, "H": 10, "S": 2268}, {"T": 2473, "La": 1, "Lo": 0.1, "S": 3645},
                       {"T": 2474, "La": 1, "Lo": 0.2, "S": 9832}]}""";
        Flow flow = work(both).most();

        assertEquals(Map.of(ELECTROLYTES, 40.0), flow.brought());
        assertEquals(Map.of(COOLANT, 5.0), flow.takenAway());
        assertEquals(0, flow.hours(), "nothing holds it");

        assertEquals(2.5, work(both).flow(300, 10, THERE).takenAway().get(COOLANT), 1e-9);
    }

    @Test
    void linksTakeMoreOnALargerPlanet() {
        double km = GAP * Math.sin(1.5) * 5_000;
        assertEquals(2 * 500 + 3_600 + 2 * (15 + 0.2 * km), factory.cpu(5_000, 0), 0.01);
        assertEquals(2 * 700 + 700 + 2 * (10 + 0.15 * km), factory.power(5_000, 0), 0.01);
        assertEquals(18 * 110, miner.cpu(5_000, 18) - miner.cpu(5_000, 0), 1e-6);
        assertEquals(18 * 550, miner.power(5_000, 18) - miner.power(5_000, 0), 1e-6);
    }

    @Test
    void aHigherLevelOfALinkTakesMore() {
        PlanetTemplateWork plain = work(PlanetTemplateFixtures.WATER.replace("\"Lv\": 1", "\"Lv\": 0"));

        double km = GAP * 5_000;
        assertEquals(0.2 * km * (Math.pow(2, 1.4) - 1), miner.cpu(5_000, 0) - plain.cpu(5_000, 0), 1e-6);
        assertEquals(0.15 * km * (Math.pow(2, 1.2) - 1), miner.power(5_000, 0) - plain.power(5_000, 0), 1e-6);
    }

    @Test
    void headsAreLeftOutUntilItFits() {
        // without heads it takes some 8,300 of the power, and each head 550
        assertEquals(18, miner.headsThatFit(CommandCenter.LEVEL_5, 3_000));
        assertEquals(15, miner.headsThatFit(CommandCenter.LEVEL_4, 3_000));
        assertEquals(6, miner.headsThatFit(CommandCenter.LEVEL_2, 3_000));
        assertEquals(-1, miner.headsThatFit(CommandCenter.LEVEL_1, 3_000), "less than one for each extractor");
        assertEquals(0, factory.headsThatFit(CommandCenter.LEVEL_1, 3_000));
        assertEquals(-1, factory.headsThatFit(CommandCenter.LEVEL_0, 3_000));
    }

    @Test
    void onlyPlanetsWithTheRawResourcesSuit() {
        assertTrue(Arrays.stream(PlanetType.values()).allMatch(factory::suits));
        assertEquals(Arrays.stream(PlanetType.values())
                        .filter(type -> type.resources().contains(AQUEOUS_LIQUIDS)).toList(),
                Arrays.stream(PlanetType.values()).filter(miner::suits).toList());

        int plant = CATALOG.items().values().stream().filter(item -> item.name().contains("High-Tech Production"))
                .findFirst().orElseThrow().typeId();
        PlanetTemplateWork highTech = work("{\"P\": [{\"T\": " + plant + ", \"La\": 1, \"Lo\": 1, \"S\": 2867}]}");
        assertEquals(List.of(PlanetType.BARREN, PlanetType.TEMPERATE),
                Arrays.stream(PlanetType.values()).filter(highTech::suits).toList());
    }

    @Test
    void aTemplateThatWorksHasNoProblems() {
        assertEquals(List.of(), factory.problems());
        assertEquals(List.of(), miner.problems());
        assertEquals(Set.of(), miner.notWorking());
    }

    @Test
    void whatKeepsAFactoryFromWorkingIsTold() {
        PlanetTemplateWork broken = work("""
                {"P": [{"T": 2474, "La": 1, "Lo": 0.0, "S": 9832}, {"T": 2474, "La": 1, "Lo": 0.1, "S": null},
                       {"T": 2473, "La": 1, "Lo": 0.2, "S": 9832}, {"T": 2544, "La": 1, "Lo": 0.3},
                       {"T": 34, "La": 1, "Lo": 0.4}, {"T": 2524, "La": 1, "Lo": 0.5}],
                 "L": [],
                 "R": [{"P": [4, 1], "T": 3645, "Q": 40}, {"P": [4, 1], "T": 2390, "Q": 39}]}""");

        assertEquals(List.of(new Problem(Flaw.NO_INPUT, 1, COOLANT, ELECTROLYTES),
                new Problem(Flaw.OUTPUT_LOST, 1, COOLANT, 0), new Problem(Flaw.NO_RECIPE, 2, 0, 0),
                new Problem(Flaw.NO_LINK, 2, 0, 0), new Problem(Flaw.UNKNOWN_BUILDING, 1, 0, 0)), broken.problems());
        assertEquals(Map.of(COOLANT, 1), broken.factories());
        assertEquals(Set.of(0, 1, 2), broken.notWorking());
    }

    @Test
    void anIdleExtractorAndARouteThatIsTooLongAreTold() {
        String line = IntStream.range(0, 8).mapToObj(i -> "{\"T\": 2544, \"La\": 1, \"Lo\": 0." + (i + 1) + "}")
                .collect(Collectors.joining(","));
        String links = IntStream.range(1, 8).mapToObj(i -> "{\"S\": " + i + ", \"D\": " + (i + 1) + ", \"Lv\": 0}")
                .collect(Collectors.joining(","));
        PlanetTemplateWork work = work("{\"P\": [" + line + ", {\"T\": 2848, \"La\": 1, \"Lo\": 1.2, \"H\": 3}],"
                + "\"L\": [" + links + "], \"R\": [{\"P\": [1,2,3,4,5,6,7], \"T\": 3645, \"Q\": 1},"
                + "{\"P\": [1,2,3,4,5,6,7,8], \"T\": 3645, \"Q\": 1}]}");

        assertEquals(List.of(new Problem(Flaw.NO_RESOURCE, 1, 0, 0), new Problem(Flaw.TOO_FAR, 1, 0, 0)),
                work.problems());
        assertEquals(Set.of(8), work.notWorking());
    }

    @Test
    void theCostIsThatOfTheCommandCenterAndTheBuildings() {
        assertEquals(CommandCenter.LEVEL_3.cost() + 2 * 250_000 + 900_000, factory.cost(CommandCenter.LEVEL_3));
    }
}
