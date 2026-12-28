package com.evefarm.service;

import com.evefarm.model.CommandCenter;
import com.evefarm.model.PlanetBuilding;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetTier;
import com.evefarm.service.ColonyDesign.Job;
import com.evefarm.service.ColonyDesign.Site;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColonyDesignTest {

    private static final PlanetCatalog CATALOG = PlanetFixtures.everyRecipe();
    private static final PlanetChains CHAINS = new PlanetChains(CATALOG);
    private static final int SMALL_PLANET = 3_000;
    private static final int GAS_GIANT = 80_000;

    private static int id(String name) {
        return PlanetFixtures.typeId(CATALOG, name);
    }

    private static Site site(CommandCenter level, int radius, double perHead, int days) {
        return new Site(level, radius, perHead, days * 24.0);
    }

    private static double most(Site site, ColonyWork work) {
        return ColonyDesign.most(site, List.of(), work, Double.MAX_VALUE);
    }

    private static ColonyWork from(PlanetTier start, String product) {
        return CHAINS.work(id(product), item -> CHAINS.tier(item) == start);
    }

    private static ColonyWork fromTheGround(String product) {
        return CHAINS.work(id(product), item -> false);
    }

    @Test
    void theWikisColonyThatMakesP2FromTheGroundFits() {
        ColonyDesign design = new ColonyDesign(site(CommandCenter.LEVEL_5, SMALL_PLANET, 4_500, 1),
                List.of(new Job(fromTheGround("Coolant"), 15)));

        assertEquals(2, design.count(PlanetBuilding.EXTRACTOR));
        assertEquals(8, design.count(PlanetBuilding.EXTRACTOR_HEAD));
        assertEquals(6, design.count(PlanetBuilding.BASIC_FACTORY));
        assertEquals(3, design.count(PlanetBuilding.ADVANCED_FACTORY));
        assertEquals(1, design.count(PlanetBuilding.LAUNCHPAD));
        assertEquals(11, design.links());
        assertTrue(design.fits());
        assertEquals(Map.of(id("Ionic Solutions"), 4, id("Aqueous Liquids"), 4), design.heads());
        assertEquals(Map.of(id("Coolant"), 3, id("Electrolytes"), 3, id("Water"), 3), design.factories());
    }

    @Test
    void theWikisFactoryColoniesFit() {
        double p2 = most(site(CommandCenter.LEVEL_3, SMALL_PLANET, 1, 1), from(PlanetTier.P1, "Coolant"));
        double p4 = most(site(CommandCenter.LEVEL_5, SMALL_PLANET, 1, 1), from(PlanetTier.P1, "Nano-Factory"));

        assertTrue(p2 >= 16 * 5, () -> "16 factories fit at level III, not only " + p2 / 5);
        assertTrue(p4 >= 0.95 && p4 <= 1.2, () -> "One an hour fits at level V, not " + p4);
    }

    @Test
    void theMostAColonyMakesFitsAndALittleMoreDoesnt() {
        Site site = site(CommandCenter.LEVEL_4, SMALL_PLANET, 1_000, 3);
        ColonyWork work = fromTheGround("Water");

        double most = most(site, work);

        assertTrue(new ColonyDesign(site, List.of(new Job(work, most))).fits());
        assertFalse(new ColonyDesign(site, List.of(new Job(work, most * 1.05))).fits());
        assertEquals(20, ColonyDesign.most(site, List.of(), work, 20));
    }

    @Test
    void theLongLinksOfAGiantPlanetLeaveLessRoom() {
        ColonyWork work = from(PlanetTier.P1, "Coolant");

        assertTrue(most(site(CommandCenter.LEVEL_5, GAS_GIANT, 1, 1), work)
                < 0.85 * most(site(CommandCenter.LEVEL_5, SMALL_PLANET, 1, 1), work));
    }

    @Test
    void aCommandCenterThatWasNeverUpgradedHasNoRoomForALaunchpad() {
        assertEquals(0, most(site(CommandCenter.LEVEL_0, SMALL_PLANET, 3_000, 1), fromTheGround("Water")), 1e-3);
    }

    @Test
    void longerBetweenVisitsTakesMoreStorage() {
        ColonyWork work = from(PlanetTier.P1, "Coolant");
        List<Job> jobs = List.of(new Job(work, 40));
        ColonyDesign daily = new ColonyDesign(site(CommandCenter.LEVEL_5, SMALL_PLANET, 1, 1), jobs);
        ColonyDesign weekly = new ColonyDesign(site(CommandCenter.LEVEL_5, SMALL_PLANET, 1, 7), jobs);

        assertEquals(1, daily.count(PlanetBuilding.LAUNCHPAD));
        assertEquals(0, daily.count(PlanetBuilding.STORAGE));
        double needed = 40 * 16 * 0.19 * 24 * 7;
        double room = weekly.count(PlanetBuilding.LAUNCHPAD) * PlanetBuilding.LAUNCHPAD.capacity()
                + weekly.count(PlanetBuilding.STORAGE) * PlanetBuilding.STORAGE.capacity();
        assertTrue(room >= needed && room < needed + 12_000, () -> room + " m3 for " + needed);
    }

    @Test
    void whatAColonyUsesOfItsOwnIsntCarried() {
        ColonyDesign design = new ColonyDesign(site(CommandCenter.LEVEL_5, SMALL_PLANET, 4_000, 1),
                List.of(new Job(from(PlanetTier.P1, "Coolant"), 10), new Job(fromTheGround("Water"), 120)));

        assertEquals(Map.of(id("Electrolytes"), 80.0), design.brought());
        assertEquals(Map.of(id("Coolant"), 10.0, id("Water"), 40.0), design.takenAway());
        assertEquals(Map.of(id("Coolant"), 10.0, id("Water"), 120.0), design.made());
    }

    @Test
    void theCostIsThatOfTheCommandCenterItsUpgradesAndTheBuildings() {
        ColonyDesign design = new ColonyDesign(site(CommandCenter.LEVEL_2, SMALL_PLANET, 3_000, 1),
                List.of(new Job(fromTheGround("Water"), 40)));

        assertEquals(90_000 + 580_000 + 930_000 + 45_000 + 75_000 + 900_000, design.cost());
    }
}
