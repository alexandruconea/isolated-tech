package com.evefarm.db.dao;

import com.evefarm.db.Database;

import java.util.LinkedHashMap;
import java.util.Map;

public final class SavedFilterDao {

    private final Database database;

    public SavedFilterDao(Database database) {
        this.database = database;
    }

    public void save(String panelKey, String name, String conditionsJson) {
        String sql = """
                INSERT INTO saved_table_filter(panel_key, name, conditions)
                VALUES (?, ?, ?)
                ON CONFLICT(panel_key, name) DO UPDATE SET conditions = excluded.conditions
                """;
        Queries.save(database, sql, "Failed to save filter '" + name + "' for " + panelKey, ps -> {
            ps.setString(1, panelKey);
            ps.setString(2, name);
            ps.setString(3, conditionsJson);
        });
    }

    public Map<String, String> byName(String panelKey) {
        Map<String, String> filters = new LinkedHashMap<>();
        Queries.each(database, "SELECT name, conditions FROM saved_table_filter WHERE panel_key = ? ORDER BY name",
                "the saved filters of " + panelKey, ps -> ps.setString(1, panelKey),
                rs -> filters.put(rs.getString("name"), rs.getString("conditions")));
        return filters;
    }
}
