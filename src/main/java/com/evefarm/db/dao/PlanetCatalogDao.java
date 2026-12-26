package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.PlanetCatalog;
import com.evefarm.model.PlanetItem;
import com.evefarm.model.PlanetSchematic;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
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
        synchronized (database) {
            Connection connection = database.connection();
            Map<Integer, Map<Integer, Integer>> inputs = new HashMap<>();
            Map<Integer, PlanetSchematic> schematics = new LinkedHashMap<>();
            Map<Integer, PlanetItem> items = new HashMap<>();
            try (Statement statement = connection.createStatement()) {
                try (ResultSet rs = statement.executeQuery(
                        "SELECT schematic_id, type_id, quantity FROM sde_planet_schematic_input")) {
                    while (rs.next()) {
                        inputs.computeIfAbsent(rs.getInt(1), ignored -> new LinkedHashMap<>())
                                .put(rs.getInt(2), rs.getInt(3));
                    }
                }
                try (ResultSet rs = statement.executeQuery("SELECT schematic_id, name, cycle_seconds, "
                        + "output_type_id, output_quantity FROM sde_planet_schematic")) {
                    while (rs.next()) {
                        int id = rs.getInt("schematic_id");
                        schematics.put(id, new PlanetSchematic(id, rs.getString("name"), rs.getInt("cycle_seconds"),
                                rs.getInt("output_type_id"), rs.getInt("output_quantity"),
                                Map.copyOf(inputs.getOrDefault(id, Map.of()))));
                    }
                }
                try (ResultSet rs = statement.executeQuery(
                        "SELECT type_id, name, group_id, volume, capacity FROM sde_planet_item")) {
                    while (rs.next()) {
                        int id = rs.getInt("type_id");
                        items.put(id, new PlanetItem(id, rs.getString("name"), rs.getInt("group_id"),
                                rs.getDouble("volume"), rs.getDouble("capacity")));
                    }
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to load the planetary data", e);
            }
            return new PlanetCatalog(schematics, items);
        }
    }
}
