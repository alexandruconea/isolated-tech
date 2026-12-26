package com.evefarm.db.dao;

import com.evefarm.db.Database;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;

public final class EntityNameCacheDao {

    private final Database database;

    public EntityNameCacheDao(Database database) {
        this.database = database;
    }

    public Optional<String> findName(long entityId) {
        return Queries.first(database, "SELECT name FROM entity_name_cache WHERE entity_id = ?",
                "the name of " + entityId, ps -> ps.setLong(1, entityId), rs -> rs.getString("name"));
    }

    public Set<Long> findExistingIds(Collection<Long> entityIds) {
        return findIdsCheckedSince(entityIds, Instant.EPOCH);
    }

    public Set<Long> findIdsCheckedSince(Collection<Long> entityIds, Instant since) {
        Set<Long> result = new HashSet<>();
        Queries.eachOf(database, "SELECT entity_id FROM entity_name_cache WHERE entity_id IN (%s) AND cached_at >= ?",
                "the saved names", entityIds, (ps, index) -> ps.setString(index, since.toString()),
                rs -> result.add(rs.getLong("entity_id")));
        return result;
    }

    public void markChecked(long entityId) {
        Queries.save(database, "UPDATE entity_name_cache SET cached_at = ? WHERE entity_id = ?",
                "Failed to update entity_name_cache for " + entityId, ps -> {
                    ps.setString(1, Instant.now().toString());
                    ps.setLong(2, entityId);
                });
    }

    public void upsert(long entityId, String name, String category) {
        String sql = """
                INSERT INTO entity_name_cache(entity_id, name, category, cached_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(entity_id) DO UPDATE SET
                  name = excluded.name,
                  category = excluded.category,
                  cached_at = excluded.cached_at
                """;
        Queries.save(database, sql, "Failed to upsert entity_name_cache for " + entityId, ps -> {
            ps.setLong(1, entityId);
            ps.setString(2, name);
            ps.setString(3, category);
            ps.setString(4, Instant.now().toString());
        });
    }
}
