package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.CorporationDao;
import com.evefarm.db.dao.CorporationIndustryDao;
import com.evefarm.db.dao.CorporationMarketDao;
import com.evefarm.db.dao.CorporationSnapshotDao;
import com.evefarm.db.dao.SkillPointFilterDao;
import com.evefarm.db.dao.SnapshotDao;
import com.evefarm.model.SkillPointFilter;
import com.evefarm.model.TrackerSnapshot;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;

class TrackerHistoryServiceTest {

    private static final long PILOT = 1L;
    private static final long ALT = 2L;
    private static final long CORPORATION = 98_000_001L;
    private static final Instant MORNING = Instant.parse("2026-10-01T08:00:00Z");
    private static final Instant NOON = Instant.parse("2026-10-01T12:00:00Z");
    private static final Instant EVENING = Instant.parse("2026-10-01T20:00:00Z");

    private SnapshotDao characters;
    private SkillPointFilterDao filters;
    private TrackerHistoryService history;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        CharacterDao characterDao = new CharacterDao(database);
        characterDao.upsert(PILOT, "Pilot", List.of(), "owner");
        characterDao.upsert(ALT, "Alt", List.of(), "owner");
        characters = new SnapshotDao(database);
        filters = new SkillPointFilterDao(database);
        CorporationSnapshotDao corporations = new CorporationSnapshotDao(database);
        history = new TrackerHistoryService(characters, new CorporationTracker(new CorporationDao(database),
                new CorporationMarketDao(database, Clock.systemUTC()), new CorporationIndustryDao(database),
                corporations, mock(IndustryCatalogService.class), mock(PriceService.class), Clock.systemUTC()),
                filters);
        characters.insert(of(PILOT, MORNING));
        characters.insert(of(PILOT, EVENING));
        characters.insert(of(ALT, EVENING));
        corporations.save(ofCorporation(), LocalDate.of(2026, 10, 1));
    }

    private static TrackerSnapshot of(long characterId, Instant at) {
        return TrackerSnapshot.of(characterId, at, 100, 0, 0, 0, 0, 0, 0, 0, 0, 5_000_000, 0, 0);
    }

    private static TrackerSnapshot ofCorporation() {
        return TrackerSnapshot.ofCorporation(CORPORATION, NOON, 1_000, 0, 0, 0, 0, 0, 0, 0);
    }

    private List<TrackerSnapshot> shown(Set<Long> characterIds, Set<Long> corporationIds) {
        return history.snapshots(characterIds, corporationIds, MORNING, EVENING);
    }

    @Test
    void theSnapshotsOfCharactersAndCorporationsAreInTheOrderOfTheirTime() {
        assertEquals(List.of(of(PILOT, MORNING), ofCorporation(), of(PILOT, EVENING)),
                shown(Set.of(PILOT), Set.of(CORPORATION)));
        assertEquals(List.of(ofCorporation()), shown(Set.of(), Set.of(CORPORATION)));
        assertEquals(List.of(of(ALT, EVENING)), shown(Set.of(ALT), Set.of()));
    }

    @Test
    void theChosenSnapshotsOfBothAreDeletedTogether() {
        history.delete(List.of(of(PILOT, EVENING), ofCorporation()));

        assertEquals(List.of(of(PILOT, MORNING), of(ALT, EVENING)), shown(Set.of(PILOT, ALT), Set.of(CORPORATION)));
    }

    @Test
    void theSkillPointFiltersAreSavedTogether() {
        history.saveSkillPointFilters(Map.of(PILOT, new SkillPointFilter(true, 5_000_000)));

        Map<Long, SkillPointFilter> changed = Map.of(PILOT, new SkillPointFilter(false, 6_000_000),
                ALT, new SkillPointFilter(true, 500_000));
        history.saveSkillPointFilters(changed);

        assertEquals(changed, history.skillPointFilters());
        assertEquals(new SkillPointFilter(false, 6_000_000), filters.find(PILOT));
        assertEquals(new SkillPointFilter(true, 0), filters.find(3L), "one nobody changed");
    }
}
