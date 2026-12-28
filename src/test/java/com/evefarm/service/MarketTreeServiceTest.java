package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.MarketTreeDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticFiles;
import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTree.Group;
import com.evefarm.model.MarketTree.Item;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MarketTreeServiceTest {

    private static final Instant START = Instant.parse("2026-12-28T12:00:00Z");
    private static final Group SHIPS = new Group(4, null, "Ships");
    private static final Group FRIGATES = new Group(5, 4, "Standard Frigates");
    private static final Item RIFTER = new Item(587, 5, "Rifter", 2_500);
    private static final Item TRITANIUM = new Item(34, 4, "Tritanium", 0.01);
    private static final String GROUPS = """
            "marketGroupID","parentGroupID","marketGroupName","description","iconID","hasTypes"
            "4","","Ships","Capsuleer spaceships","1443","0"
            "5","4","Standard Frigates","Small, fast vessels","1443","1"
            "9","","Ship Equipment","Nothing here is published","1432","1"
            "10","4","","A group without a name","365","1"
            """;
    private static final String TYPES = """
            typeID,typeName,volume,published,marketGroupID,packagedVolume
            587,Rifter,27289,1,5,2500
            34,Tritanium,0.01,1,4,
            2,Corporation,0,1,,0
            3,Old Module,5,0,9,5
            35,,0.01,1,4,0.01
            """;

    private final StaticFiles files = StaticFiles.of(Map.of("invMarketGroups.csv", GROUPS, "invTypes.csv", TYPES));
    private final Clock clock = mock(Clock.class);
    private Database database;
    private MarketTreeService service;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        now(START);
        service = service();
    }

    private void now(Instant time) {
        when(clock.instant()).thenReturn(time);
    }

    private MarketTreeService service() {
        return new MarketTreeService(files.open(clock), new MarketTreeDao(database), new SettingsDao(database), clock);
    }

    @Test
    void whatIsSoldIsReadWithItsGroupsAndThePackagedVolume() {
        MarketTree tree = MarketTreeService.parse(GROUPS, TYPES);

        assertEquals(List.of(SHIPS), tree.topGroups());
        assertEquals(List.of(FRIGATES), tree.groupsIn(SHIPS));
        assertEquals(List.of(RIFTER, TRITANIUM), tree.everythingIn(SHIPS));
    }

    @Test
    void theGroupsAreDownloadedOnceAMonth() {
        assertTrue(service.saved().isEmpty());

        MarketTree first = service.refreshIfStale().orElseThrow();
        assertEquals(first, service.saved());
        assertTrue(service.refreshIfStale().isEmpty());

        MarketTreeService nextStart = service();
        assertEquals(List.of(RIFTER, TRITANIUM), nextStart.saved().everythingIn(SHIPS));
        assertTrue(nextStart.refreshIfStale().isEmpty());
        files.wasAskedFor("invMarketGroups.csv", 1);

        now(START.plus(Duration.ofDays(31)));
        files.has("invMarketGroups.csv", GROUPS.replace("Standard Frigates", "Frigates"));
        assertEquals("Frigates", nextStart.refreshIfStale().orElseThrow().group(5).orElseThrow().name());
        assertEquals("Frigates", service().saved().group(5).orElseThrow().name());
    }

    @Test
    void withoutTheFilesTheSavedGroupsAreKept() {
        files.cannotGive("invMarketGroups.csv");
        assertThrows(IllegalStateException.class, service::refreshIfStale);

        files.has("invMarketGroups.csv", "marketGroupID,parentGroupID\n4,\n");
        assertEquals("Nothing sold on the market was found in the static data - has its format changed?",
                assertThrows(IllegalStateException.class, () -> service().refreshIfStale()).getMessage());

        files.has("invMarketGroups.csv", GROUPS);
        MarketTreeService working = service();
        working.refreshIfStale();
        now(START.plus(Duration.ofDays(31)));
        files.cannotGive("invMarketGroups.csv");
        assertTrue(working.refreshIfStale().isEmpty());
        assertEquals(2, working.saved().items().size());
    }
}
