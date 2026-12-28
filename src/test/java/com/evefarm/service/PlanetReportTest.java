package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import com.evefarm.model.PlanetPin;
import com.evefarm.model.PlanetRoute;
import com.evefarm.service.PlanetReport.Kind;
import com.evefarm.service.PlanetReport.Problem;
import com.evefarm.service.PlanetReport.Urgency;
import com.evefarm.util.DateUtil;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static com.evefarm.service.PlanetFixtures.AQUEOUS_LIQUIDS;
import static com.evefarm.service.PlanetFixtures.COMMAND_CENTER;
import static com.evefarm.service.PlanetFixtures.EXTRACTOR;
import static com.evefarm.service.PlanetFixtures.LAUNCHPAD;
import static com.evefarm.service.PlanetFixtures.WATER;
import static com.evefarm.service.PlanetFixtures.WATER_SCHEMATIC;
import static com.evefarm.service.PlanetFixtures.building;
import static com.evefarm.service.PlanetFixtures.colony;
import static com.evefarm.service.PlanetFixtures.extractor;
import static com.evefarm.service.PlanetFixtures.factory;
import static com.evefarm.service.PlanetFixtures.route;
import static org.junit.jupiter.api.Assertions.assertEquals;

class PlanetReportTest {

    private static final Instant T0 = Instant.parse("2026-10-01T00:00:00Z");

    private final PlanetCatalog catalog = PlanetFixtures.catalog();

    private static Instant after(long minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private List<String> said(PlanetColony colony, Instant now) {
        return PlanetReport.problems(colony, catalog, now).stream()
                .map(problem -> PlanetReport.describe(problem, catalog, now))
                .toList();
    }

    private static List<PlanetRoute> extractorToStorageToFactory() {
        return List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000), route(2, 1, 3, AQUEOUS_LIQUIDS, 3000),
                route(3, 3, 1, WATER, 20));
    }

    private static PlanetColony extraction(int perCycle, Instant expires) {
        return colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, perCycle, 3600, T0, expires), factory(3, WATER_SCHEMATIC)),
                extractorToStorageToFactory());
    }

    @Test
    void extractorsThatStopOrHaveNoProgramAreReported() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 1000, 3600, T0, after(300)),
                        building(4, EXTRACTOR, Map.of())),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000)));

        assertEquals(List.of("Extractor has no program", "Extractor stops in 5h"), said(colony, T0));
        assertEquals(List.of("Extractor has no program", "Extractor stopped 1h ago"), said(colony, after(360)));
    }

    @Test
    void howSoonAProblemIsDependsOnTheTimeLookedAt() {
        Problem stops = new Problem(Kind.EXTRACTOR_ENDS, after(48 * 60), 1, 0);

        assertEquals(Urgency.LATER, stops.urgency(T0));
        assertEquals(Urgency.SOON, stops.urgency(after(24 * 60)));
        assertEquals(Urgency.NOW, stops.urgency(after(48 * 60)));
        assertEquals(Urgency.NOW, new Problem(Kind.EXTRACTOR_IDLE, null, 1, 0).urgency(T0));
    }

    @Test
    void factoriesThatRunOutOfInputsAreReportedBeforeTheyDo() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of(AQUEOUS_LIQUIDS, 9000L)),
                        factory(2, WATER_SCHEMATIC)),
                List.of(route(1, 1, 2, AQUEOUS_LIQUIDS, 3000), route(2, 2, 1, WATER, 20)));

        assertEquals(List.of("Water factory runs out of inputs in 1h 30m"), said(colony, T0));
        assertEquals(List.of("Water factory is idle"), said(colony, after(120)));
    }

    @Test
    void factoriesEmptiedByTheEndOfTheExtractionAreNotReportedSeparately() {
        assertEquals(List.of("Extractor stops in 4h"), said(extraction(1000, after(240)), T0));
    }

    @Test
    void factoriesThatGoOnForADayAndStopLaterAreStillReported() {
        List<Problem> problems = PlanetReport.problems(colony(T0,
                List.of(building(1, LAUNCHPAD, Map.of(AQUEOUS_LIQUIDS, 600_000L)),
                        extractor(2, AQUEOUS_LIQUIDS, 1000, 3600, T0, after(240)), factory(3, WATER_SCHEMATIC)),
                extractorToStorageToFactory()), catalog, T0);

        assertEquals(List.of(Kind.EXTRACTOR_ENDS, Kind.FACTORY_STOPS), problems.stream().map(Problem::kind).toList());
    }

    @Test
    void aStorageThatOverflowsIsReportedBeforeAndWhileItIsFull() {
        PlanetColony colony = colony(T0, List.of(building(1, COMMAND_CENTER, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600))),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000)));

        assertEquals(List.of("Command center full in 3h", "Extractor stops in 10h"), said(colony, T0));
        assertEquals(List.of("Command center is full", "Extractor stops in 6h"), said(colony, after(240)));
    }

    @Test
    void theStateOfAColonyIsGivenForTheTimeAsked() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of(AQUEOUS_LIQUIDS, 9000L)),
                        factory(2, WATER_SCHEMATIC), building(5, COMMAND_CENTER, Map.of()),
                        extractor(6, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600))),
                List.of(route(1, 1, 2, AQUEOUS_LIQUIDS, 3000), route(2, 2, 1, WATER, 20)));

        PlanetReport.Snapshot snapshot = PlanetReport.snapshot(colony, catalog, after(31));

        assertEquals(List.of(new PlanetReport.Factories(WATER, 1, 1, 40)), snapshot.factories());
        assertEquals(List.of(new PlanetReport.Extractor(AQUEOUS_LIQUIDS, 35_156, T0, after(600))),
                snapshot.extractors());
        assertEquals(1, snapshot.storages().size(), "an empty command center is not worth a line");
        PlanetReport.Storage launchpad = snapshot.storages().getFirst();
        assertEquals(Map.of(WATER, 20L), launchpad.contents());
        assertEquals(3.8, launchpad.used(), 1e-9);
        assertEquals(10_000, launchpad.capacity());
    }

    @Test
    void anExtractorPastItsProgramGivesNothing() {
        PlanetColony colony = colony(T0, List.of(extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(60)),
                new PlanetPin(3, EXTRACTOR, Map.of(), null, null, null, null, null)), List.of());

        List<PlanetReport.Extractor> extractors = PlanetReport.snapshot(colony, catalog, after(90)).extractors();

        assertEquals(List.of(0L, 0L), extractors.stream().map(PlanetReport.Extractor::perHour).toList());
    }

    @Test
    void aColonyWithoutANameIsCalledByItsSystem() {
        PlanetColony unnamed = new PlanetColony(42, "Pilot", 101, null, "lava", 1, "Uedama", 0.5, 0, T0, List.of(),
                List.of());

        assertEquals("Uedama (Lava)", PlanetReport.colonyName(unnamed));
    }

    @Test
    void timesAreWrittenShort() {
        assertEquals("1m", DateUtil.span(Duration.ofSeconds(20)));
        assertEquals("45m", DateUtil.span(Duration.ofMinutes(45)));
        assertEquals("2h", DateUtil.span(Duration.ofHours(2)));
        assertEquals("1h 30m", DateUtil.span(Duration.ofMinutes(-90)));
        assertEquals("1d 2h", DateUtil.span(Duration.ofHours(26)));
        assertEquals("2d", DateUtil.span(Duration.ofHours(48)));
    }
}
