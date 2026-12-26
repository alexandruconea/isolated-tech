package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.AssetEntry;
import com.evefarm.model.AssetRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class AssetDao {

    private final Database database;

    public AssetDao(Database database) {
        this.database = database;
    }

    public void replaceForCharacter(long characterId, List<AssetEntry> entries) {
        String deleteSql = "DELETE FROM asset_current WHERE character_id = ?";
        String insertSql = """
                INSERT INTO asset_current(
                  character_id, item_id, type_id, quantity, location_id, location_flag,
                  is_singleton, is_blueprint_copy, name, container_name, unit_price, total_value, fetched_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        String now = Instant.now().toString();
        database.transaction("Failed to replace assets for character " + characterId, connection -> {
            try (PreparedStatement del = connection.prepareStatement(deleteSql)) {
                del.setLong(1, characterId);
                del.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                for (AssetEntry entry : entries) {
                    ps.setLong(1, characterId);
                    ps.setLong(2, entry.itemId());
                    ps.setInt(3, entry.typeId());
                    ps.setLong(4, entry.quantity());
                    JdbcUtil.setNullable(ps, 5, entry.locationId());
                    ps.setString(6, entry.locationFlag());
                    ps.setInt(7, entry.isSingleton() ? 1 : 0);
                    ps.setInt(8, entry.blueprintCopy() ? 1 : 0);
                    ps.setString(9, entry.name());
                    ps.setString(10, entry.containerName());
                    ps.setDouble(11, entry.unitPrice());
                    ps.setDouble(12, entry.totalValue());
                    ps.setString(13, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            archiveMonth(connection, characterId, now.substring(0, 7));
        });
    }

    private static void archiveMonth(Connection connection, long characterId, String month) throws SQLException {
        try (PreparedStatement del = connection.prepareStatement(
                "DELETE FROM asset_archive WHERE character_id = ? AND month = ?")) {
            del.setLong(1, characterId);
            del.setString(2, month);
            del.executeUpdate();
        }
        try (PreparedStatement copy = connection.prepareStatement("""
                INSERT INTO asset_archive(character_id, month, captured_at, item_id, type_id, quantity, location_id,
                                          location_flag, is_singleton, is_blueprint_copy, name, container_name,
                                          unit_price, total_value)
                SELECT character_id, ?, fetched_at, item_id, type_id, quantity, location_id, location_flag,
                       is_singleton, is_blueprint_copy, name, container_name, unit_price, total_value
                FROM asset_current WHERE character_id = ?
                """)) {
            copy.setString(1, month);
            copy.setLong(2, characterId);
            copy.executeUpdate();
        }
    }

    public List<ArchivedMonth> listArchivedMonths() {
        String sql = """
                WITH RECURSIVE saved(character_id, month) AS (
                  SELECT c.character_id,
                         (SELECT MAX(a.month) FROM asset_archive a WHERE a.character_id = c.character_id)
                  FROM characters c
                  WHERE c.removed_at IS NULL
                  UNION ALL
                  SELECT s.character_id,
                         (SELECT MAX(a.month) FROM asset_archive a
                          WHERE a.character_id = s.character_id AND a.month < s.month)
                  FROM saved s
                  WHERE s.month IS NOT NULL
                )
                SELECT s.month, MAX((SELECT a.captured_at FROM asset_archive a
                                     WHERE a.character_id = s.character_id AND a.month = s.month
                                     LIMIT 1)) AS captured_at
                FROM saved s
                WHERE s.month IS NOT NULL
                GROUP BY s.month
                ORDER BY s.month DESC
                """;
        return Queries.list(database, sql, "the archived asset months",
                rs -> new ArchivedMonth(rs.getString("month"), rs.getString("captured_at")));
    }

    public record ArchivedMonth(String month, String lastSavedAt) {
    }

    public double sumTotalValue(long characterId) {
        return Queries.first(database,
                "SELECT COALESCE(SUM(total_value), 0) AS total FROM asset_current WHERE character_id = ?",
                "the value of the assets of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> rs.getDouble("total")).orElse(0.0);
    }

    public Map<Long, String> findNames(long characterId) {
        return Queries.map(database,
                "SELECT item_id, name FROM asset_current WHERE character_id = ? AND name IS NOT NULL",
                "the asset names of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> rs.getLong("item_id"), rs -> rs.getString("name"));
    }

    public Map<Integer, Long> usableStock(Long solarSystemId) {
        String sql = """
                SELECT a.type_id, SUM(a.quantity) AS quantity
                FROM asset_current a
                JOIN characters c ON c.character_id = a.character_id
                LEFT JOIN location_cache l ON l.location_id = a.location_id
                WHERE c.removed_at IS NULL AND a.is_singleton = 0 AND a.quantity > 0
                  AND COALESCE(a.location_flag, '') NOT LIKE '%Slot%'
                  AND COALESCE(a.location_flag, '') NOT IN ('HiddenModifiers', 'AssetSafety')
                  AND (? IS NULL OR l.system_id = ? AND l.location_type NOT IN ('refused', 'unknown'))
                GROUP BY a.type_id
                """;
        return Queries.map(database, sql, "the items in stock", ps -> {
            JdbcUtil.setNullable(ps, 1, solarSystemId);
            JdbcUtil.setNullable(ps, 2, solarSystemId);
        }, rs -> rs.getInt("type_id"), rs -> rs.getLong("quantity"));
    }

    public List<AssetRow> listRows() {
        return queryRows("asset_current", null, null, null, false);
    }

    public List<AssetRow> listArchivedRows(String month) {
        return queryRows("asset_archive", month, null, null, false);
    }

    public Optional<AssetRow> mostValuable(Set<Long> characterIdFilter, String categoryName) {
        return queryRows("asset_current", null, characterIdFilter, categoryName, true).stream().findFirst();
    }

    private List<AssetRow> queryRows(String table, String month, Set<Long> characterIdFilter, String categoryName,
                                     boolean mostValuableOnly) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.item_id, a.character_id, c.character_name, a.type_id,
                       COALESCE(t.name, 'Type #' || a.type_id)
                           || CASE WHEN a.is_blueprint_copy = 1 THEN ' (Blueprint Copy)' ELSE '' END AS type_name,
                       t.group_name, t.category_name, a.quantity, a.container_name,
                       a.location_flag, a.is_singleton, t.volume, a.unit_price, a.total_value,
                       %s
                FROM %s a
                JOIN characters c ON c.character_id = a.character_id
                LEFT JOIN type_cache t ON t.type_id = a.type_id
                %s
                WHERE c.removed_at IS NULL
                """.formatted(Queries.PLACE_COLUMNS, table, Queries.PLACE_TABLES));
        if (month != null) {
            sql.append(" AND a.month = ?");
        }
        if (characterIdFilter != null && !characterIdFilter.isEmpty()) {
            String placeholders = JdbcUtil.placeholders(characterIdFilter.size());
            sql.append(" AND a.character_id IN (").append(placeholders).append(")");
        }
        if (categoryName != null) {
            sql.append(" AND t.category_name = ?");
        }
        sql.append(mostValuableOnly ? " ORDER BY a.unit_price DESC, a.total_value DESC LIMIT 1"
                : " ORDER BY a.total_value DESC");

        Map<Long, AssetRow.Place> places = new HashMap<>();
        return Queries.list(database, sql.toString(), "the assets", ps -> {
            int index = 1;
            if (month != null) {
                ps.setString(index++, month);
            }
            if (characterIdFilter != null) {
                index = JdbcUtil.setAll(ps, index, characterIdFilter);
            }
            if (categoryName != null) {
                ps.setString(index, categoryName);
            }
        }, rs -> new AssetRow(
                rs.getLong("item_id"),
                rs.getLong("character_id"),
                rs.getString("character_name"),
                rs.getInt("type_id"),
                rs.getString("type_name"),
                rs.getString("group_name"),
                rs.getString("category_name"),
                rs.getLong("quantity"),
                Queries.place(rs, places),
                rs.getString("container_name"),
                rs.getString("location_flag"),
                rs.getInt("is_singleton") == 1,
                rs.getDouble("volume"),
                rs.getDouble("unit_price"),
                rs.getDouble("total_value"),
                false));
    }
}
