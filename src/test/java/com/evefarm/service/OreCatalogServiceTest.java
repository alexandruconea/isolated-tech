package com.evefarm.service;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.OreDao;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.StaticFiles;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreKind;
import com.evefarm.model.OreMaterial;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreCatalogServiceTest {

    private static final String GROUPS = """
            \uFEFFgroupID,categoryID,groupName,iconID,useBasePrice,anchored,anchorable,fittableNonSingleton,published
            462,25,Veldspar,None,1,0,0,0,1
            465,25,Ice,None,1,0,0,0,1
            1884,25,Ubiquitous Moon Asteroids,None,1,0,0,0,1
            711,2,Harvestable Cloud,None,1,0,0,0,1
            4168,2,Compressed Gas,None,1,0,0,0,1
            4915,4,Prismaticite,None,1,0,0,0,1
            18,4,Mineral,None,1,0,0,0,1
            10,2,Stargate,None,0,1,0,0,1
            25,6,Frigate,None,0,0,0,0,1
            """;

    private static final String TYPES = """
            typeID,groupID,typeName,description,mass,volume,capacity,portionSize,raceID,basePrice,published,marketGroupID,iconID,soundID,graphicID
            34,18,Tritanium,,0,0.01,0,1,None,2,1,1857,None,None,None
            1230,462,Veldspar,"Common ore, found everywhere",1e+35,0.1,0,100,None,2,1,516,None,None,None
            62516,462,Compressed Veldspar,,1e+35,0.001,0,100,None,200,1,1942,None,None,None
            16262,465,Clear Icicle,,1000,1000,0,1,None,0,1,1855,None,None,None
            99999,462,Test Veldspar,,1e+35,0.1,0,100,None,0,0,None,None,None,None
            28432,462,Batch Compressed Veldspar,,1e+35,0.15,0,1,None,0,1,1942,None,None,None
            45490,1884,Zeolites,,0,10,0,100,None,0,1,2396,None,None,None
            49787,462,Mordunium of a site,,0,0.1,0,100,None,0,1,516,None,None,None
            30370,711,Fullerite-C50,,0,1,0,1,None,0,1,1859,None,None,None
            62399,4168,Compressed Fullerite-C50,,0,0.1,0,1,None,0,1,1859,None,None,None
            90041,4915,Prismaticite,,0,40,0,100,None,0,1,3776,None,None,None
            90307,4915,Compressed Prismaticite,,0,0.4,0,100,None,0,1,3776,None,None,None
            29624,10,Stargate (Caldari System),,0,0,0,1,None,0,1,None,None,None,None
            587,25,Rifter,,1067000,27289,140,1,2,0,1,64,None,None,None
            """;

    private static final String MATERIALS = """
            typeID,materialTypeID,quantity
            1230,34,400
            28432,34,400
            16262,16274,69
            16262,16275,35
            587,34,9000
            """;

    @Test
    void rawOresGetTheirCompressedFormsAndWhatTheyRefineInto() {
        Map<Integer, Ore> ores = OreCatalogService.parse(GROUPS, TYPES, MATERIALS).ores();

        assertEquals(List.of(1230, 16262, 45490, 49787, 30370, 90041), List.copyOf(ores.keySet()));
        assertEquals(new Ore(1230, "Veldspar", 462, "Veldspar", 0.1, 100, true, 62516, 0.001, 28432, 0.15,
                Map.of(34, 400L)), ores.get(1230));
        Ore gas = ores.get(30370);
        assertEquals(62399, gas.compressedTypeId());
        assertEquals(Map.of(), gas.materials(), "gas can't be reprocessed");
        Ore ice = ores.get(16262);
        assertEquals(1, ice.portionSize());
        assertNull(ice.compressedTypeId(), "no compressed ice in this export");
        assertEquals(Map.of(16274, 69L, 16275, 35L), ice.materials());
    }

    @Test
    void oresAreSortedIntoKinds() {
        Map<Integer, Ore> ores = OreCatalogService.parse(GROUPS, TYPES, MATERIALS).ores();

        assertEquals(OreKind.ORE, ores.get(1230).kind());
        assertEquals(OreKind.ORE, ores.get(90041).kind());
        assertEquals(OreKind.ICE, ores.get(16262).kind());
        assertEquals(OreKind.GAS, ores.get(30370).kind());
        assertEquals(OreKind.MOON, ores.get(45490).kind());
        assertEquals("R4", ores.get(45490).moonRarity());
        assertEquals("", ores.get(1230).moonRarity());
    }

    @Test
    void anOreThatRefinesIntoOneRandomMineralGetsTheAverage() {
        OreCatalog catalog = OreCatalogService.parse(GROUPS, TYPES, MATERIALS);

        Ore prismaticite = catalog.ores().get(90041);
        assertEquals(8, prismaticite.materials().size());
        assertTrue(prismaticite.materials().get(34) > 90_000);
        assertEquals(new OreMaterial(34, "Tritanium", 0.01, OreMaterial.MINERALS), catalog.materials().get(34));
        assertEquals("Tritanium", catalog.materialName(34));
        assertEquals("Type #11399", catalog.materialName(11399), "not in this export");
    }

    @Test
    void oresThatCanNoLongerBeMinedAreNotOffered() {
        Map<Integer, Ore> ores = OreCatalogService.parse(GROUPS, TYPES, MATERIALS).ores();

        assertFalse(ores.get(49787).onMarket());
        assertTrue(ores.get(1230).onMarket());
    }

    @Test
    void anEmptyExportGivesNoOres() {
        assertEquals(OreCatalog.EMPTY, OreCatalogService.parse("", "", ""));
    }

    @Test
    void theOresAreDownloadedOnceAndKept() {
        StaticFiles files = StaticFiles.of(Map.of("invGroups.csv", GROUPS, "invTypes.csv", TYPES,
                "invTypeMaterials.csv", MATERIALS));
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        OreCatalogService service = service(files, database);
        assertEquals(Map.of(), service.ores());

        service.refreshIfStale();
        service.refreshIfStale();
        service(files, database).refreshIfStale();

        files.wasAskedFor("invTypes.csv", 1);
        assertEquals(OreCatalogService.parse(GROUPS, TYPES, MATERIALS), service.catalog());
        assertEquals(service.catalog(), service(files, database).catalog(), "read again from the database");
    }

    @Test
    void theOresFromBeforeStayWhenTheNewFilesHaveNone() {
        StaticFiles files = StaticFiles.of(Map.of("invGroups.csv", GROUPS, "invTypes.csv", TYPES,
                "invTypeMaterials.csv", MATERIALS));
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        service(files, database).refreshIfStale();
        new SettingsDao(database).set(SettingsDao.ORE_CATALOG_IMPORTED_AT,
                Instant.now().minus(Duration.ofDays(40)).toString());
        files.has("invGroups.csv", "groupID,groupName\n");

        OreCatalogService service = service(files, database);
        try (LogLines log = new LogLines(CatalogRefresh.class.getName())) {
            service.refreshIfStale();
            assertEquals(1, log.all().size(), () -> String.valueOf(log.all()));
        }

        assertEquals("Veldspar", service.ores().get(1230).name());
    }

    private static OreCatalogService service(StaticFiles files, Database database) {
        return new OreCatalogService(files.open(), new OreDao(database), new SettingsDao(database));
    }
}
