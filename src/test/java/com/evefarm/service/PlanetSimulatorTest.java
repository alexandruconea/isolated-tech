package com.evefarm.service;

import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetColony;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.evefarm.service.PlanetFixtures.AQUEOUS_LIQUIDS;
import static com.evefarm.service.PlanetFixtures.COMMAND_CENTER;
import static com.evefarm.service.PlanetFixtures.LAUNCHPAD;
import static com.evefarm.service.PlanetFixtures.WATER;
import static com.evefarm.service.PlanetFixtures.WATER_SCHEMATIC;
import static com.evefarm.service.PlanetFixtures.building;
import static com.evefarm.service.PlanetFixtures.colony;
import static com.evefarm.service.PlanetFixtures.extractor;
import static com.evefarm.service.PlanetFixtures.factory;
import static com.evefarm.service.PlanetFixtures.route;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetSimulatorTest {

    private static final Instant T0 = Instant.parse("2026-10-01T00:00:00Z");

    private final PlanetCatalog catalog = PlanetFixtures.catalog();

    private static Instant after(long minutes) {
        return T0.plus(Duration.ofMinutes(minutes));
    }

    private PlanetSimulator.State at(PlanetColony colony, long minutes) {
        return PlanetSimulator.run(colony, catalog, after(minutes));
    }

    @Test
    void anExtractorGivesWhatCcpsFormulaSays() {
        // worked out apart from this code, from the formula CCP documents for Planetary Industry
        assertEquals(35_156, PlanetSimulator.extractorOutput(9000, 3600, 0));
        assertEquals(33_582, PlanetSimulator.extractorOutput(9000, 3600, 1));
        assertEquals(28_481, PlanetSimulator.extractorOutput(9000, 3600, 5));
        assertEquals(16_917, PlanetSimulator.extractorOutput(9000, 3600, 23));
        assertEquals(24_261, PlanetSimulator.extractorOutput(6965, 1800, 0));
        assertEquals(13_903, PlanetSimulator.extractorOutput(6965, 1800, 3));
        assertEquals(973, PlanetSimulator.extractorOutput(1000, 900, 10));
    }

    private static PlanetColony waterFactory(long aqueousInStorage) {
        return colony(T0, List.of(building(1, LAUNCHPAD, Map.of(AQUEOUS_LIQUIDS, aqueousInStorage)),
                        factory(2, WATER_SCHEMATIC)),
                List.of(route(1, 1, 2, AQUEOUS_LIQUIDS, 3000), route(2, 2, 1, WATER, 20)));
    }

    @Test
    void aFactoryWorksFromStorageUntilItRunsOut() {
        PlanetColony colony = waterFactory(9000);

        PlanetSimulator.State working = at(colony, 31);
        assertEquals(Set.of(2L), working.producing());
        assertEquals(Map.of(WATER, 20L), working.contentsOf(1));
        assertEquals(Map.of(AQUEOUS_LIQUIDS, 3000L), working.contentsOf(2), "what the next cycle takes");

        PlanetSimulator.State done = at(colony, 180);
        assertEquals(Set.of(), done.producing());
        assertEquals(Map.of(WATER, 60L), done.contentsOf(1));
        assertEquals(after(90), done.lastFinished().get(2L));
    }

    @Test
    void aCycleAlreadyRunningIsFinished() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        factory(2, WATER_SCHEMATIC, after(-10))),
                List.of(route(1, 2, 1, WATER, 20)));

        assertEquals(Map.of(), at(colony, 19).contentsOf(1));
        assertEquals(Map.of(WATER, 20L), at(colony, 20).contentsOf(1));
    }

    @Test
    void whatIsExtractedGoesToTheFactoryFirstAndTheRestToStorage() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600)), factory(3, WATER_SCHEMATIC)),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000), route(2, 2, 3, AQUEOUS_LIQUIDS, 3000),
                        route(3, 1, 3, AQUEOUS_LIQUIDS, 3000), route(4, 3, 1, WATER, 20)));

        PlanetSimulator.State state = at(colony, 60);

        assertEquals(Set.of(3L), state.producing());
        assertEquals(Map.of(AQUEOUS_LIQUIDS, 32_156L), state.contentsOf(1));
    }

    @Test
    void aRouteCarriesNoMoreThanItsQuantity() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600))),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1000)));

        assertEquals(Map.of(AQUEOUS_LIQUIDS, 2000L), at(colony, 120).contentsOf(1));
    }

    @Test
    void anExpiredProgramExtractsNothingMore() {
        PlanetColony colony = colony(T0, List.of(building(1, LAUNCHPAD, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(120))),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000)));

        assertEquals(Map.of(AQUEOUS_LIQUIDS, 35_156L + 33_582L), at(colony, 600).contentsOf(1));
    }

    @Test
    void whatWasExtractedBeforeTheColonyWasViewedIsNotCountedTwice() {
        PlanetColony colony = colony(after(90), List.of(building(1, LAUNCHPAD, Map.of(AQUEOUS_LIQUIDS, 35_156L)),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600))),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000)));

        assertEquals(Map.of(AQUEOUS_LIQUIDS, 35_156L + 33_582L), at(colony, 120).contentsOf(1));
    }

    @Test
    void aFullStorageLosesWhatDoesNotFit() {
        // 500 m3 hold 100,000 units; the third cycle is the first that does not fit
        PlanetColony colony = colony(T0, List.of(building(1, COMMAND_CENTER, Map.of()),
                        extractor(2, AQUEOUS_LIQUIDS, 9000, 3600, T0, after(600))),
                List.of(route(1, 2, 1, AQUEOUS_LIQUIDS, 1_000_000)));

        assertTrue(at(colony, 120).firstLoss().isEmpty());
        PlanetSimulator.State full = at(colony, 600);
        assertEquals(Map.of(AQUEOUS_LIQUIDS, 100_000L), full.contentsOf(1));
        assertEquals(after(180), full.firstLoss().get(1L));
    }
}
