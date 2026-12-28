package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.AbyssalRunDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalLoot;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssLootService.LootResult;
import com.evefarm.service.AbyssRunService.Details;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class AbyssRunServiceTest {

    private static final long PILOT = 90_000_001L;
    private static final AbyssalLoot DATABASES = new AbyssalLoot(48121, "Triglavian Survey Database", 12, 100_000.0);
    private static final AbyssalCargo CARGO = new AbyssalCargo("Nanite Repair Paste\t50",
            "Nanite Repair Paste\t41\nTriglavian Survey Database\t12");

    private SettingsDao settings;
    private AbyssRunService runs;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Abyss Runner", List.of(), "owner");
        settings = new SettingsDao(database);
        runs = new AbyssRunService(new AbyssalRunDao(database), settings);
    }

    private AbyssalRun save(String startedAt, AbyssalCargo cargo, boolean newCargoAfter) {
        Instant started = Instant.parse(startedAt);
        runs.save(new AbyssalRun(0, PILOT, "Abyss Runner", started, 872, null, null, null, null, "Gila", true, 0, null,
                null), List.of(), cargo, newCargoAfter);
        return runs.runs().stream().filter(run -> run.startedAt().equals(started)).findFirst().orElseThrow();
    }

    private String cargoBeforeTheNextRun() {
        return settings.getOrDefault(SettingsDao.ABYSS_CARGO_PREFIX + PILOT, "none");
    }

    @Test
    void theCargoAfterTheLatestRunIsTheOneBeforeTheNext() {
        save("2026-09-28T18:00:00Z", CARGO, true);

        assertEquals(CARGO.after(), cargoBeforeTheNextRun());
    }

    @Test
    void theCargoOfAnOlderRunOrOneThatWasNotChangedIsLeftAlone() {
        save("2026-09-28T18:00:00Z", CARGO, false);
        save("2026-09-27T18:00:00Z", CARGO, true);

        assertEquals("none", cargoBeforeTheNextRun());
    }

    @Test
    void aRunIsOpenedWithItsCargoAndLoot() {
        AbyssalRun older = save("2026-09-27T18:00:00Z", null, false);
        AbyssalRun latest = save("2026-09-28T18:00:00Z", null, false);

        Optional<AbyssalRun> counted = runs.saveLoot(older.id(),
                new LootResult(List.of(DATABASES), List.of(), List.of()), CARGO);

        assertEquals(Optional.of(older.withLootValue(1_200_000)), counted);
        assertEquals(List.of(latest, older.withLootValue(1_200_000)), runs.runs());
        assertEquals(new Details(CARGO, List.of(DATABASES), false), runs.details(older));
        assertEquals(new Details(null, List.of(), true), runs.details(latest));
    }

    @Test
    void theLootOfADeletedRunIsNotSaved() {
        AbyssalRun run = save("2026-09-28T18:00:00Z", null, false);
        runs.delete(run.id());

        assertEquals(Optional.empty(), runs.saveLoot(run.id(),
                new LootResult(List.of(DATABASES), List.of(), List.of()), CARGO));
        assertEquals(List.of(), runs.runs());
    }

    @Test
    void severalItemsAreIgnoredAndTakenBackAtOnce() {
        runs.ignore(Map.of(34, "Tritanium", 35, "Pyerite", 36, "Mexallon"));
        runs.stopIgnoring(List.of(34, 36));

        assertEquals(Map.of(35, "Pyerite"), runs.ignoredItems());
    }
}
