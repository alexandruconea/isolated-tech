package com.evefarm.db.dao;

import com.evefarm.db.Database;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;

public final class UpdateCooldownDao {

    private final Database database;

    public UpdateCooldownDao(Database database) {
        this.database = database;
    }

    public Optional<Instant> findLastRefreshed(String category) {
        return Queries.first(database, "SELECT last_refreshed_at FROM update_cooldown WHERE category = ?",
                "the update cooldown of " + category, ps -> ps.setString(1, category),
                rs -> Instant.parse(rs.getString("last_refreshed_at")));
    }

    public Map<String, Instant> findAll() {
        return Queries.map(database, "SELECT category, last_refreshed_at FROM update_cooldown",
                "the update cooldowns", rs -> rs.getString("category"),
                rs -> Instant.parse(rs.getString("last_refreshed_at")));
    }

    public void markRefreshed(String category) {
        String sql = """
                INSERT INTO update_cooldown(category, last_refreshed_at)
                VALUES (?, ?)
                ON CONFLICT(category) DO UPDATE SET last_refreshed_at = excluded.last_refreshed_at
                """;
        Queries.save(database, sql, "Failed to mark update cooldown for " + category, ps -> {
            ps.setString(1, category);
            ps.setString(2, Instant.now().toString());
        });
    }
}
