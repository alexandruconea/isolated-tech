package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.model.CharacterClones;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CharacterCloneDaoTest {

    private static final long PILOT = 42L;
    private static final Instant READ = Instant.parse("2026-12-25T10:00:00Z");

    private Database database;
    private CharacterCloneDao clones;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Pilot", List.of(), "a");
        clones = new CharacterCloneDao(database);
    }

    private static CharacterClones two() {
        return new CharacterClones(PILOT, 60_003_760L, Instant.parse("2026-12-24T08:00:00Z"), READ, List.of(
                new CharacterClones.Clone(CharacterClones.CURRENT, null, null, List.of(9899, 9941)),
                new CharacterClones.Clone(7, 1_030_000_000_000L, "PvP", List.of())));
    }

    @Test
    void theClonesComeBackAsTheyWereSaved() {
        clones.save(two());

        CharacterClones read = clones.find(PILOT).orElseThrow();

        assertEquals(two(), read);
        assertEquals(List.of(9899, 9941), read.currentImplants());
        assertEquals(1, read.jumpClones().size());
    }

    @Test
    void savingAgainReplacesThem() {
        clones.save(two());
        CharacterClones later = new CharacterClones(PILOT, null, null, READ, List.of(
                new CharacterClones.Clone(CharacterClones.CURRENT, null, null, List.of())));

        clones.save(later);

        assertEquals(later, clones.find(PILOT).orElseThrow());
    }

    @Test
    void aCharacterNeverReadHasNone() {
        assertTrue(clones.find(PILOT).isEmpty());
    }

    @Test
    void removingTheCharacterForgetsTheClones() {
        clones.save(two());

        new CharacterDao(database).remove(PILOT);

        assertTrue(clones.find(PILOT).isEmpty());
    }

    @Test
    void theSlotOfAnImplantIsKept() {
        assertTrue(clones.slot(9899).isEmpty());

        clones.saveSlot(9899, 1);
        clones.saveSlot(9899, 1);

        assertEquals(1, clones.slot(9899).orElseThrow());
    }
}
