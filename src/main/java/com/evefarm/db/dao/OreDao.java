package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.Ore;
import com.evefarm.model.OreCatalog;
import com.evefarm.model.OreMaterial;

import java.sql.PreparedStatement;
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
        return Queries.count(database, "SELECT COUNT(name) FROM sde_ore", "the ore catalog");
    }

    public OreCatalog load() {
        String what = "the ore catalog";
        return database.read(what, ignored -> {
            Map<Integer, Map<Integer, Long>> materials = new HashMap<>();
            Queries.each(database, "SELECT type_id, material_type_id, quantity FROM sde_ore_material", what,
                    rs -> materials.computeIfAbsent(rs.getInt(1), id -> new LinkedHashMap<>())
                            .put(rs.getInt(2), rs.getLong(3)));
            Map<Integer, Ore> ores = new LinkedHashMap<>();
            Queries.each(database, "SELECT * FROM sde_ore", what, rs -> {
                int typeId = rs.getInt("type_id");
                ores.put(typeId, new Ore(typeId, rs.getString("name"), rs.getInt("group_id"),
                        rs.getString("family"), rs.getDouble("volume"), rs.getInt("portion_size"),
                        rs.getBoolean("on_market"), JdbcUtil.getNullableInt(rs, "compressed_type_id"),
                        rs.getDouble("compressed_volume"), JdbcUtil.getNullableInt(rs, "batch_type_id"),
                        rs.getDouble("batch_volume"), Map.copyOf(materials.getOrDefault(typeId, Map.of()))));
            });
            Map<Integer, OreMaterial> refined = new LinkedHashMap<>();
            Queries.each(database, "SELECT * FROM sde_refined_material", what, rs -> {
                int typeId = rs.getInt("type_id");
                refined.put(typeId, new OreMaterial(typeId, rs.getString("name"), rs.getDouble("volume"),
                        rs.getInt("group_id")));
            });
            return new OreCatalog(ores, refined);
        });
    }
}
