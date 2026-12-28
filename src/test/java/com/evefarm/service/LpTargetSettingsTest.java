package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.LpTargets;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LpTargetSettingsTest {

    private static final long CALDARI_NAVY = 1000035;
    private static final long SISTERS = 1000130;

    private SettingsDao settings;
    private LpTargetSettings targets;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        targets = new LpTargetSettings(settings);
    }

    @Test
    void everyCorporationHasTheSameTargetUntilItGetsItsOwn() {
        settings.set(SettingsDao.LP_STORE_TARGET_ISK_PER_LP, "800.0");
        assertEquals(800, targets.targets().of(CALDARI_NAVY), "the target saved before there was one for each");

        targets.set(CALDARI_NAVY, 1_250.5);
        targets.setDefault(600);

        assertEquals(1_250.5, targets.targets().of(CALDARI_NAVY));
        assertEquals(600, targets.targets().of(SISTERS));
    }

    @Test
    void aTargetCanBeChangedAndRemoved() {
        targets.set(CALDARI_NAVY, 900);
        targets.set(SISTERS, 1_100);
        targets.set(CALDARI_NAVY, 950);
        assertEquals(Map.of(CALDARI_NAVY, 950.0, SISTERS, 1_100.0), targets.targets().own());

        targets.remove(CALDARI_NAVY);
        targets.remove(12345);

        assertEquals(Map.of(SISTERS, 1_100.0), targets.targets().own());
        assertEquals(SettingsDao.DEFAULT_LP_STORE_TARGET_ISK_PER_LP, targets.targets().of(CALDARI_NAVY));
    }

    @Test
    void onlyATargetThatWasSetIsAChosenOne() {
        assertEquals(Optional.empty(), targets.chosen(CALDARI_NAVY), "500 is only assumed");

        targets.setDefault(700);
        targets.set(SISTERS, 0);

        assertEquals(Optional.of(700.0), targets.chosen(CALDARI_NAVY));
        assertEquals(Optional.empty(), targets.chosen(SISTERS), "0 is no target");
    }

    @Test
    void damagedTargetsAreLeftOut() {
        settings.set(SettingsDao.LP_STORE_CORPORATION_TARGETS, "{\"1000035\":-5,\"1000130\":null,\"1000127\":10}");
        assertEquals(Map.of(1000127L, 10.0), targets.targets().own());

        settings.set(SettingsDao.LP_STORE_CORPORATION_TARGETS, "not json");
        assertEquals(Map.of(), targets.targets().own());
    }

    @Test
    void lpIsWorthTheTargetOfItsCorporation() {
        LpTargets some = new LpTargets(500, Map.of(CALDARI_NAVY, 800.0, SISTERS, 800.0, 1L, 0.0));

        assertEquals(new LpTargets.Worth(100 * 800 + 10 * 500, null), some.worth(Map.of(CALDARI_NAVY, 100L, 2L, 10L)));
        assertEquals(new LpTargets.Worth(110 * 800, 800.0), some.worth(Map.of(CALDARI_NAVY, 100L, SISTERS, 10L)),
                "one target for all of it");
        assertFalse(some.worth(Map.of(1L, 100L)).hasTarget());
        assertTrue(some.worth(Map.of()).hasTarget(), "no LP, but there are targets for it");
        assertEquals(new LpTargets.Worth(0, 500.0), new LpTargets(500, Map.of()).worth(Map.of()));
        assertEquals(0, new LpTargets(-3, Map.of()).of(CALDARI_NAVY));
    }
}
