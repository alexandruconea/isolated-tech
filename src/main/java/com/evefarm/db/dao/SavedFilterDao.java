package com.evefarm.db.dao;

import com.evefarm.db.Database;

import java.util.List;
import java.util.Optional;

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

    public List<String> listNames(String panelKey) {
        return Queries.list(database, "SELECT name FROM saved_table_filter WHERE panel_key = ? ORDER BY name",
                "the saved filters of " + panelKey, ps -> ps.setString(1, panelKey), rs -> rs.getString("name"));
    }

    public Optional<String> find(String panelKey, String name) {
        return Queries.first(database, "SELECT conditions FROM saved_table_filter WHERE panel_key = ? AND name = ?",
                "the saved filter '" + name + "' of " + panelKey, ps -> {
                    ps.setString(1, panelKey);
                    ps.setString(2, name);
                }, rs -> rs.getString("conditions"));
    }
}
