package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class PlanetCatalogDao {

    private final Database database;

    public PlanetCatalogDao(Database database) {
        this.database = database;
    }

    public void replaceAll(PlanetCatalog catalog) {
        database.transaction("Failed to save the planetary data", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DELETE FROM sde_planet_schematic_input");
                statement.execute("DELETE FROM sde_planet_schematic");
                statement.execute("DELETE FROM sde_planet_item");
            }
            try (PreparedStatement schematic = connection.prepareStatement("INSERT INTO sde_planet_schematic"
                    + "(schematic_id, name, cycle_seconds, output_type_id, output_quantity) VALUES (?, ?, ?, ?, ?)");
                 PreparedStatement input = connection.prepareStatement("INSERT INTO sde_planet_schematic_input"
                         + "(schematic_id, type_id, quantity) VALUES (?, ?, ?)");
                 PreparedStatement item = connection.prepareStatement("INSERT INTO sde_planet_item"
                         + "(type_id, name, group_id, volume, capacity) VALUES (?, ?, ?, ?, ?)")) {
                for (PlanetSchematic entry : catalog.schematics().values()) {
                    schematic.setInt(1, entry.schematicId());
                    schematic.setString(2, entry.name());
                    schematic.setInt(3, entry.cycleSeconds());
                    schematic.setInt(4, entry.outputTypeId());
                    schematic.setInt(5, entry.outputQuantity());
                    schematic.addBatch();
                    for (Map.Entry<Integer, Integer> part : entry.inputs().entrySet()) {
                        input.setInt(1, entry.schematicId());
                        input.setInt(2, part.getKey());
                        input.setInt(3, part.getValue());
                        input.addBatch();
                    }
                }
                for (PlanetItem entry : catalog.items().values()) {
                    item.setInt(1, entry.typeId());
                    item.setString(2, entry.name());
                    item.setInt(3, entry.groupId());
                    item.setDouble(4, entry.volume());
                    item.setDouble(5, entry.capacity());
                    item.addBatch();
                }
                schematic.executeBatch();
                input.executeBatch();
                item.executeBatch();
            }
        });
    }

    public PlanetCatalog loadAll() {
        String what = "the planetary data";
        return database.read(what, ignored -> {
            Map<Integer, Map<Integer, Integer>> inputs = new HashMap<>();
            Queries.each(database, "SELECT schematic_id, type_id, quantity FROM sde_planet_schematic_input", what,
                    rs -> inputs.computeIfAbsent(rs.getInt(1), id -> new LinkedHashMap<>())
                            .put(rs.getInt(2), rs.getInt(3)));
            Map<Integer, PlanetSchematic> schematics = new LinkedHashMap<>();
            Queries.each(database, "SELECT schematic_id, name, cycle_seconds, output_type_id, output_quantity "
                    + "FROM sde_planet_schematic", what, rs -> {
                int id = rs.getInt("schematic_id");
                schematics.put(id, new PlanetSchematic(id, rs.getString("name"), rs.getInt("cycle_seconds"),
                        rs.getInt("output_type_id"), rs.getInt("output_quantity"),
                        Map.copyOf(inputs.getOrDefault(id, Map.of()))));
            });
            Map<Integer, PlanetItem> items = Queries.map(database,
                    "SELECT type_id, name, group_id, volume, capacity FROM sde_planet_item", what,
                    rs -> rs.getInt("type_id"), rs -> new PlanetItem(rs.getInt("type_id"), rs.getString("name"),
                            rs.getInt("group_id"), rs.getDouble("volume"), rs.getDouble("capacity")));
            return new PlanetCatalog(schematics, items);
        });
    }
}
