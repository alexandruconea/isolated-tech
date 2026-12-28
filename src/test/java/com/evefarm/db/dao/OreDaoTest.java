package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

class OreDaoTest {

    private Database database;
    private OreDao dao;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        dao = new OreDao(database);
    }

    @Test
    void oresComeBackWithTheirMineralsAndCompressedForms() {
        OreCatalog catalog = OreFixture.catalog(OreFixture.VELDSPAR, OreFixture.OMBER, OreFixture.FULLERITE_C50);

        dao.replaceAll(catalog);

        assertEquals(3, dao.countNamed());
        assertEquals(catalog, dao.load());
    }

    @Test
    void aNewCatalogLeavesNothingFromTheOldOne() {
        dao.replaceAll(OreFixture.catalog(OreFixture.VELDSPAR, OreFixture.SCORDITE));
        Ore rebalanced = OreFixture.ore(1230, "Veldspar", 462, "Veldspar", 0.1, 100, 62516, null,
                Map.of(OreFixture.TRITANIUM, 415L));
        OreCatalog catalog = new OreCatalog(Map.of(1230, rebalanced), Map.of());

        dao.replaceAll(catalog);

        assertEquals(1, dao.countNamed());
        assertEquals(catalog, dao.load());
    }

    @Test
    void oresSavedByAnOlderVersionCanStillBeRead() throws SQLException {
        try (Statement statement = database.connection().createStatement()) {
            statement.executeUpdate(
                    "INSERT INTO sde_ore(type_id, portion_size, compressed_type_id) VALUES (1230, 100, 62516)");
            statement.executeUpdate(
                    "INSERT INTO sde_ore_material(type_id, material_type_id, quantity) VALUES (1230, 34, 400)");
        }

        assertEquals(0, dao.countNamed());
        Ore veldspar = dao.load().ores().get(1230);
        assertEquals(100, veldspar.portionSize());
        assertEquals(62516, veldspar.compressedTypeId());
        assertEquals(Map.of(34, 400L), veldspar.materials());
        assertNull(veldspar.name());
        assertFalse(veldspar.onMarket());
    }
}
