package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AlertServiceTest {

    @TempDir
    Path logs;

    private final List<NotificationService.Notification> shown = new ArrayList<>();
    private final List<String> said = new ArrayList<>();
    private Database database;
    private SettingsDao settings;
    private AggroWatchService watch;
    private AlertService alerts;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        watch = new AggroWatchService(() -> logs, Map::of, Clock.systemUTC());
        alerts = new AlertService(watch, settings, said::add);
        alerts.addListener(shown::add);
    }

    @AfterEach
    void tearDown() {
        watch.want("alerts", false);
        database.close();
    }

    private static AggroWatchService.Threat threat(AggroWatchService.Kind kind, String source) {
        return new AggroWatchService.Threat("Mara Voss", kind, source);
    }

    @Test
    void aPlayerAttackAndALostCloakAreShownAndSaid() {
        alerts.onThreat(threat(AggroWatchService.Kind.PLAYER_ATTACK, "Some Pilot[TICK](Sabre)"));
        alerts.onThreat(threat(AggroWatchService.Kind.DECLOAK, "proximity to a nearby Astero"));

        assertEquals(List.of(
                new NotificationService.Notification("Mara Voss is under attack", "By Some Pilot (Sabre)"),
                new NotificationService.Notification("Mara Voss was decloaked", "Proximity to a nearby Astero")),
                shown);
        assertEquals(List.of("Mara Voss is under attack", "Mara Voss was decloaked"), said);
    }

    @Test
    void npcsStaySilentUntilAskedFor() {
        alerts.onThreat(threat(AggroWatchService.Kind.NPC_ATTACK, "Guristas Nullifier"));
        assertEquals(List.of(), shown);
        assertEquals(List.of(), said);

        settings.set(SettingsDao.ALERT_NPC_ATTACK, "true");
        alerts.onThreat(threat(AggroWatchService.Kind.NPC_ATTACK, "Guristas Nullifier"));

        assertEquals(List.of(new NotificationService.Notification("NPCs are attacking Mara Voss",
                "By Guristas Nullifier")), shown);
        assertEquals(List.of("Aggro on Mara Voss"), said);
    }

    @Test
    void theAbyssVoiceAlreadySaysNpcAggro() {
        settings.set(SettingsDao.ALERT_NPC_ATTACK, "true");
        settings.set(SettingsDao.ABYSS_AGGRO_VOICE, "true");

        alerts.onThreat(threat(AggroWatchService.Kind.NPC_ATTACK, "Guristas Nullifier"));

        assertEquals(1, shown.size());
        assertEquals(List.of(), said);
    }

    @Test
    void eachWayOfTellingCanBeSwitchedOff() {
        settings.set(SettingsDao.ALERT_DESKTOP, "false");
        alerts.onThreat(threat(AggroWatchService.Kind.PLAYER_ATTACK, "Some Pilot"));
        settings.set(SettingsDao.ALERT_DESKTOP, "true");
        settings.set(SettingsDao.ALERT_VOICE, "false");
        alerts.onThreat(threat(AggroWatchService.Kind.DECLOAK, "a pulse"));
        settings.set(SettingsDao.ALERT_PLAYER_ATTACK, "false");
        alerts.onThreat(threat(AggroWatchService.Kind.PLAYER_ATTACK, "Some Pilot"));

        assertEquals(List.of("Mara Voss is under attack"), said);
        assertEquals(List.of("Mara Voss was decloaked"),
                shown.stream().map(NotificationService.Notification::caption).toList());
    }

    @Test
    void theLogsAreReadOnlyWhileThereIsSomethingToTellAndAWayToTellIt() {
        alerts.apply();
        assertTrue(watch.isRunning());

        settings.set(SettingsDao.ALERT_PLAYER_ATTACK, "false");
        settings.set(SettingsDao.ALERT_DECLOAK, "false");
        alerts.apply();
        assertFalse(watch.isRunning());

        settings.set(SettingsDao.ALERT_DECLOAK, "true");
        settings.set(SettingsDao.ALERT_VOICE, "false");
        settings.set(SettingsDao.ALERT_DESKTOP, "false");
        alerts.apply();
        assertFalse(watch.isRunning());

    }

    @Test
    void theTestShowsAndSaysAnExampleOnlyInTheTickedWays() {
        alerts.preview(true, false);
        assertEquals(List.of("Your character is under attack"),
                shown.stream().map(NotificationService.Notification::caption).toList());
        assertEquals("By A Pilot (Rifter)", shown.getFirst().text());
        assertEquals(List.of(), said);

        alerts.preview(false, true);
        assertEquals(List.of("Your character is under attack"), said);
    }

    @Test
    void anAttackerIsDescribedByNameAndShip() {
        assertEquals("Some Pilot (Sabre)", AlertService.describe("Some Pilot[TICK](Sabre)"));
        assertEquals("Some Pilot", AlertService.describe("Some Pilot[TICK]"));
        assertEquals("Some Pilot Proteus <ABC>", AlertService.describe("Some Pilot Proteus <ABC>"));
    }
}
