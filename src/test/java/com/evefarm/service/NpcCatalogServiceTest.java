package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.KillDao;
import com.evefarm.db.dao.NpcTypeDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticFiles;
import com.evefarm.model.ItemType;
import com.evefarm.model.NpcType;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NpcCatalogServiceTest {

    private static final String GROUPS = """
            \uFEFFgroupID,categoryID,groupName,published
            559,11,Asteroid Guristas Officer,0
            562,11,Asteroid Guristas Frigate,0
            38,7,Shield Extender,1
            """;

    private static final String TYPES = """
            typeID,groupID,typeName,description,volume,published,marketGroupID
            13536,559,Estamel Tharchon,"An officer, and a rare one",0,0,None
            16037,562,Guristas Arrogator,,0,0,None
            3841,38,Large Shield Extender II,,50,1,606
            14045,38,Estamel's Modified Shield Extender,,50,1,606
            99999,38,A test extender,,50,0,606
            99998,38,A bound extender,,50,1,None
            """;

    private static final String META_TYPES = """
            typeID,parentTypeID,metaGroupID
            3841,3839,2
            14045,3839,5
            """;

    private final StaticFiles files = StaticFiles.of(Map.of("invGroups.csv", GROUPS, "invTypes.csv", TYPES,
            "invMetaTypes.csv", META_TYPES));
    private Database database;
    private SettingsDao settings;
    private NpcTypeDao npcs;
    private ItemTypeDao items;
    private KillDao kills;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        settings = new SettingsDao(database);
        npcs = new NpcTypeDao(database);
        items = new ItemTypeDao(database);
        kills = new KillDao(database);
    }

    private NpcCatalogService service() {
        return new NpcCatalogService(files.open(), npcs, items, settings, kills);
    }

    @Test
    void theNpcsAndTheItemsOnTheMarketAreDownloadedOnceAndKept() {
        NpcCatalogService service = service();
        service.refreshIfStale();
        service.refreshIfStale();
        service().refreshIfStale();

        files.wasAskedFor("invTypes.csv", 1);
        assertEquals(Set.of("Estamel Tharchon"), service.catalog().officerNames());
        assertEquals(Set.of("Estamel Tharchon"), service().catalog().officerNames(), "read again from the database");
        assertEquals(Set.of(new NpcType(13536, "Estamel Tharchon", 559, "Asteroid Guristas Officer"),
                new NpcType(16037, "Guristas Arrogator", 562, "Asteroid Guristas Frigate")),
                Set.copyOf(npcs.listAll()));
        assertEquals(Set.of(new ItemType(3841, "Large Shield Extender II", false),
                new ItemType(14045, "Estamel's Modified Shield Extender", true)), Set.copyOf(items.listAll()));
    }

    @Test
    void theGameLogsAreReadAgainAfterTheNpcsAreDownloaded() {
        new CharacterDao(database).upsert(1, "Malpais Legate", List.of(), null);
        kills.saveProgress("20261227_120000_1.txt", 100, 3);

        service().refreshIfStale();

        assertTrue(kills.findProgress("20261227_120000_1.txt").isEmpty(), "an officer in it wasn't recognized before");
    }

    @Test
    void whatWasDownloadedBeforeStaysWhenTheNewFilesHaveNoNpcs() {
        service().refreshIfStale();
        settings.set(SettingsDao.NPC_CATALOG_IMPORTED_AT, Instant.now().minus(Duration.ofDays(40)).toString());
        files.has("invGroups.csv", "groupID,groupName\n");

        try (LogLines log = new LogLines(CatalogRefresh.class.getName())) {
            service().refreshIfStale();

            assertEquals(1, log.all().size(), () -> String.valueOf(log.all()));
        }
        assertEquals(Set.of("Estamel Tharchon"), service().catalog().officerNames());
        assertEquals(2, items.count());
    }

    @Test
    void theAppWorksOnWithoutTheNpcsWhenTheyCannotBeDownloaded() {
        files.cannotGive("invTypes.csv");

        try (LogLines log = new LogLines(NpcCatalogService.class.getName())) {
            service().refreshIfStale();

            assertEquals(1, log.all().size(), () -> String.valueOf(log.all()));
        }
        assertTrue(service().catalog().isEmpty());
    }
}
