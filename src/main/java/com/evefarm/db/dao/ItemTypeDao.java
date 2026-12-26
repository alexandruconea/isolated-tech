package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.ItemType;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class ItemTypeDao {

    private final Database database;

    public ItemTypeDao(Database database) {
        this.database = database;
    }

    public void replaceAll(List<ItemType> items) {
        String insertSql = "INSERT INTO sde_item_type(type_id, type_name, is_officer) VALUES (?, ?, ?)";
        database.transaction("Failed to replace the item catalog", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.execute("DELETE FROM sde_item_type");
            }
            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                for (ItemType item : items) {
                    ps.setInt(1, item.typeId());
                    ps.setString(2, item.typeName());
                    ps.setInt(3, item.officer() ? 1 : 0);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public int count() {
        return Queries.count(database, "SELECT COUNT(*) FROM sde_item_type", "the item types");
    }

    public List<ItemType> listAll() {
        return Queries.list(database, "SELECT type_id, type_name, is_officer FROM sde_item_type", "the item types",
                ItemTypeDao::item);
    }

    public List<ItemType> search(String text, int limit) {
        String sql = """
                SELECT type_id, type_name, is_officer FROM sde_item_type
                WHERE type_name LIKE ? ESCAPE '\\'
                ORDER BY is_officer DESC, type_name LIMIT ?
                """;
        String pattern = "%" + text.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return query(sql, pattern, limit);
    }

    public Map<String, ItemType> findByNames(Collection<String> names) {
        Map<String, ItemType> result = new HashMap<>();
        List<String> wanted = names.stream().filter(name -> name != null && !name.isBlank()).toList();
        Queries.eachOf(database, "SELECT type_id, type_name, is_officer FROM sde_item_type "
                + "WHERE type_name COLLATE NOCASE IN (%s)", "the item types", wanted, rs -> {
            ItemType type = item(rs);
            result.put(type.typeName().toLowerCase(Locale.ROOT), type);
        });
        return result;
    }

    public List<ItemType> listOfficerItems(String prefix) {
        String sql = """
                SELECT type_id, type_name, is_officer FROM sde_item_type
                WHERE is_officer = 1 AND type_name LIKE ? ESCAPE '\\'
                ORDER BY type_name LIMIT ?
                """;
        String pattern = prefix.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
        return query(sql, pattern, 500);
    }

    private List<ItemType> query(String sql, String pattern, int limit) {
        return Queries.list(database, sql, "the item types", ps -> {
            ps.setString(1, pattern);
            ps.setInt(2, limit);
        }, ItemTypeDao::item);
    }

    private static ItemType item(ResultSet rs) throws SQLException {
        return new ItemType(rs.getInt("type_id"), rs.getString("type_name"), rs.getInt("is_officer") == 1);
    }
}
