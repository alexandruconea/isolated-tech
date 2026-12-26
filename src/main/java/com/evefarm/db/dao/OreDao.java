package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

public final class OreDao {

    private final Database database;

    public OreDao(Database database) {
        this.database = database;
    }

    public void replaceAll(OreCatalog catalog) {
        database.transaction("Failed to save the ore catalog", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DELETE FROM sde_ore_material");
                statement.execute("DELETE FROM sde_ore");
                statement.execute("DELETE FROM sde_refined_material");
            }
            try (PreparedStatement ore = connection.prepareStatement("""
                    INSERT INTO sde_ore(type_id, portion_size, compressed_type_id, name, group_id, family, volume,
                        on_market, compressed_volume, batch_type_id, batch_volume)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """);
                 PreparedStatement material = connection.prepareStatement(
                         "INSERT INTO sde_ore_material(type_id, material_type_id, quantity) VALUES (?, ?, ?)")) {
                for (Ore entry : catalog.ores().values()) {
                    ore.setInt(1, entry.typeId());
                    ore.setInt(2, entry.portionSize());
                    JdbcUtil.setNullable(ore, 3, entry.compressedTypeId());
                    ore.setString(4, entry.name());
                    ore.setInt(5, entry.groupId());
                    ore.setString(6, entry.family());
                    ore.setDouble(7, entry.volume());
                    ore.setBoolean(8, entry.onMarket());
                    ore.setDouble(9, entry.compressedVolume());
                    JdbcUtil.setNullable(ore, 10, entry.batchTypeId());
                    ore.setDouble(11, entry.batchVolume());
                    ore.addBatch();
                    for (Map.Entry<Integer, Long> part : entry.materials().entrySet()) {
                        material.setInt(1, entry.typeId());
                        material.setInt(2, part.getKey());
                        material.setLong(3, part.getValue());
                        material.addBatch();
                    }
                }
                ore.executeBatch();
                material.executeBatch();
            }
            try (PreparedStatement refined = connection.prepareStatement(
                    "INSERT INTO sde_refined_material(type_id, name, volume, group_id) VALUES (?, ?, ?, ?)")) {
                for (OreMaterial entry : catalog.materials().values()) {
                    refined.setInt(1, entry.typeId());
                    refined.setString(2, entry.name());
                    refined.setDouble(3, entry.volume());
                    refined.setInt(4, entry.groupId());
                    refined.addBatch();
                }
                refined.executeBatch();
            }
        });
    }

    public int countNamed() {
        synchronized (database) {
            try (Statement statement = database.connection().createStatement();
                 ResultSet rs = statement.executeQuery("SELECT COUNT(name) FROM sde_ore")) {
                rs.next();
                return rs.getInt(1);
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to count the ore catalog", e);
            }
        }
    }

    public OreCatalog load() {
        synchronized (database) {
            Connection connection = database.connection();
            Map<Integer, Map<Integer, Long>> materials = new HashMap<>();
            Map<Integer, Ore> ores = new LinkedHashMap<>();
            Map<Integer, OreMaterial> refined = new LinkedHashMap<>();
            try (Statement statement = connection.createStatement()) {
                try (ResultSet rs = statement.executeQuery(
                        "SELECT type_id, material_type_id, quantity FROM sde_ore_material")) {
                    while (rs.next()) {
                        materials.computeIfAbsent(rs.getInt(1), ignored -> new LinkedHashMap<>())
                                .put(rs.getInt(2), rs.getLong(3));
                    }
                }
                try (ResultSet rs = statement.executeQuery("SELECT * FROM sde_ore")) {
                    while (rs.next()) {
                        int typeId = rs.getInt("type_id");
                        ores.put(typeId, new Ore(typeId, rs.getString("name"), rs.getInt("group_id"),
                                rs.getString("family"), rs.getDouble("volume"), rs.getInt("portion_size"),
                                rs.getBoolean("on_market"), JdbcUtil.getNullableInt(rs, "compressed_type_id"),
                                rs.getDouble("compressed_volume"), JdbcUtil.getNullableInt(rs, "batch_type_id"),
                                rs.getDouble("batch_volume"),
                                Map.copyOf(materials.getOrDefault(typeId, Map.of()))));
                    }
                }
                try (ResultSet rs = statement.executeQuery("SELECT * FROM sde_refined_material")) {
                    while (rs.next()) {
                        int typeId = rs.getInt("type_id");
                        refined.put(typeId, new OreMaterial(typeId, rs.getString("name"), rs.getDouble("volume"),
                                rs.getInt("group_id")));
                    }
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to load the ore catalog", e);
            }
            return new OreCatalog(ores, refined);
        }
    }
}
