package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.PlanetCatalogDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticFiles;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetSchematic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PlanetCatalogServiceTest {

    private static final String SCHEMATICS = """
            \uFEFFschematicID,schematicName,cycleTime
            121,Water,1800
            999,Without an output,1800
            """;

    private static final String TYPE_MAP = """
            schematicID,typeID,quantity,isInput
            121,3645,20,0
            121,2268,3000,1
            999,2268,3000,1
            """;

    private static final String TYPES = """
            typeID,groupID,typeName,description,mass,volume,capacity,published
            2268,1033,Aqueous Liquids,"A liquid, found on planets",0,0.005,0,1
            3645,1042,Water,,0,0.19,0,1
            2544,1030,Barren Launchpad,,0,0,10000,1
            2848,1063,Barren Extractor Control Unit,,0,0,0,1
            2400,1029,Unpublished Storage,,0,0,12000,0
            587,25,Rifter,,1067000,27289,140,1
            """;

    private final StaticFiles files = StaticFiles.of(Map.of("planetSchematics.csv", SCHEMATICS,
            "planetSchematicsTypeMap.csv", TYPE_MAP, "invTypes.csv", TYPES));
    private PlanetCatalogDao dao;
    private SettingsDao settings;
    private PlanetCatalogService service;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        dao = new PlanetCatalogDao(database);
        settings = new SettingsDao(database);
        service = service();
    }

    private PlanetCatalogService service() {
        return new PlanetCatalogService(files.open(), dao, settings);
    }

    @Test
    void onlyWhatAColonyCanHoldIsKept() {
        PlanetCatalog catalog = PlanetCatalogService.parse(SCHEMATICS, TYPE_MAP, TYPES);

        assertEquals(Map.of(121, new PlanetSchematic(121, "Water", 1800, 3645, 20, Map.of(2268, 3000))),
                catalog.schematics());
        assertEquals(Set.of(2268, 3645, 2544, 2848), catalog.items().keySet());
        assertEquals(10_000, catalog.item(2544).capacity());
        assertEquals(0.19, catalog.item(3645).volume());
    }

    @Test
    void theDataIsDownloadedOnceAndKept() {
        service.refreshIfStale();
        service.refreshIfStale();
        service().refreshIfStale();

        files.wasAskedFor("invTypes.csv", 1);
        assertEquals("Water", service().catalog().schematic(121).name());
        assertEquals(Map.of(2268, 3000), dao.loadAll().schematic(121).inputs());
    }

    @Test
    void anOldCopyIsUsedWhenANewOneCannotBeHad() {
        service.refreshIfStale();
        settings.set(SettingsDao.PLANETARY_CATALOG_IMPORTED_AT,
                Instant.now().minus(Duration.ofDays(40)).toString());
        files.cannotGive("planetSchematics.csv");
        PlanetCatalogService later = service();

        later.refreshIfStale();
        later.refreshIfStale();

        assertEquals("Water", later.catalog().schematic(121).name());
        files.wasAskedFor("planetSchematics.csv", 2);
    }

    @Test
    void withoutAnyCopyTheFailureIsSaid() {
        files.cannotGive("planetSchematics.csv");

        IllegalStateException failure = assertThrows(IllegalStateException.class, service::refreshIfStale);

        assertEquals("Couldn't download EVE's planetary data from Fuzzwork", failure.getMessage());
    }
}
