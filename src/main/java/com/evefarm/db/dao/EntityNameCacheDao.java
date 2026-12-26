package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.Party;

import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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

    public Map<Long, String> findNames(Collection<Long> entityIds) {
        Map<Long, String> names = new HashMap<>();
        Queries.eachOf(database, "SELECT entity_id, name FROM entity_name_cache WHERE entity_id IN (%s)",
                "the saved names", entityIds, rs -> names.put(rs.getLong("entity_id"), rs.getString("name")));
        return names;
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

    public void markChecked(Collection<Long> entityIds) {
        String now = Instant.now().toString();
        database.transaction("Failed to update the saved names", connection -> Queries.saveAll(connection,
                "UPDATE entity_name_cache SET cached_at = ? WHERE entity_id = ?", entityIds, (ps, id) -> {
                    ps.setString(1, now);
                    ps.setLong(2, id);
                }));
    }

    public void saveAll(Collection<Party> entities) {
        String sql = """
                INSERT INTO entity_name_cache(entity_id, name, category, cached_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(entity_id) DO UPDATE SET
                  name = excluded.name,
                  category = excluded.category,
                  cached_at = excluded.cached_at
                """;
        String now = Instant.now().toString();
        database.transaction("Failed to save the names of characters and corporations",
                connection -> Queries.saveAll(connection, sql, entities, (ps, entity) -> {
                    ps.setLong(1, entity.id());
                    ps.setString(2, entity.name());
                    ps.setString(3, entity.category());
                    ps.setString(4, now);
                }));
    }
}
