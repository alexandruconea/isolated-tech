package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PlanetColonyDao {

    public record Entry(long planetId, long systemId, String planetType, String planetName, int upgradeLevel,
                        String lastUpdate, String layoutJson) {
    }

    public record Stored(long characterId, String characterName, long planetId, long systemId, String systemName,
                         Double security, String planetType, String planetName, int upgradeLevel, String lastUpdate,
                         String layoutJson) {
    }

    private final Database database;

    public PlanetColonyDao(Database database) {
        this.database = database;
    }

    public void replaceForCharacter(long characterId, List<Entry> colonies) {
        String sql = """
                INSERT INTO planet_colony(character_id, planet_id, solar_system_id, planet_type, planet_name,
                  upgrade_level, last_update, layout_json, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String now = Instant.now().toString();
        database.transaction("Failed to save the colonies of character " + characterId, connection -> {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM planet_colony WHERE character_id = ?")) {
                delete.setLong(1, characterId);
                delete.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                for (Entry colony : colonies) {
                    ps.setLong(1, characterId);
                    ps.setLong(2, colony.planetId());
                    ps.setLong(3, colony.systemId());
                    ps.setString(4, colony.planetType());
                    ps.setString(5, colony.planetName());
                    ps.setInt(6, colony.upgradeLevel());
                    ps.setString(7, colony.lastUpdate());
                    ps.setString(8, colony.layoutJson());
                    ps.setString(9, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public Map<Long, String> planetNames(long characterId) {
        synchronized (database) {
            Map<Long, String> names = new HashMap<>();
            try (PreparedStatement ps = database.connection().prepareStatement(
                    "SELECT planet_id, planet_name FROM planet_colony WHERE character_id = ? "
                            + "AND planet_name IS NOT NULL")) {
                ps.setLong(1, characterId);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        names.put(rs.getLong(1), rs.getString(2));
                    }
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to read the planet names", e);
            }
            return names;
        }
    }

    public List<Stored> list() {
        String sql = """
                SELECT p.character_id, c.character_name, p.planet_id, p.solar_system_id,
                       COALESCE(m.name, l.name, 'System #' || p.solar_system_id) AS system_name, m.security,
                       p.planet_type, p.planet_name, p.upgrade_level, p.last_update, p.layout_json
                FROM planet_colony p
                JOIN characters c ON c.character_id = p.character_id
                LEFT JOIN sde_map_system m ON m.system_id = p.solar_system_id
                LEFT JOIN location_cache l ON l.location_id = p.solar_system_id
                WHERE c.removed_at IS NULL
                ORDER BY c.character_name, p.planet_name, p.planet_id
                """;
        synchronized (database) {
            List<Stored> result = new ArrayList<>();
            try (PreparedStatement ps = database.connection().prepareStatement(sql);
                 ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    result.add(new Stored(rs.getLong("character_id"), rs.getString("character_name"),
                            rs.getLong("planet_id"), rs.getLong("solar_system_id"), rs.getString("system_name"),
                            JdbcUtil.getNullableDouble(rs, "security"), rs.getString("planet_type"),
                            rs.getString("planet_name"), rs.getInt("upgrade_level"), rs.getString("last_update"),
                            rs.getString("layout_json")));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to list the planetary colonies", e);
            }
            return result;
        }
    }
}
