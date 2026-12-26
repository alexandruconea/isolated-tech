package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.TypeInfo;

import java.time.Instant;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class TypeCacheDao {

    private final Database database;

    public TypeCacheDao(Database database) {
        this.database = database;
    }

    public Optional<TypeInfo> find(int typeId) {
        return Queries.first(database, "SELECT * FROM type_cache WHERE type_id = ?", "type " + typeId,
                ps -> ps.setInt(1, typeId), rs -> new TypeInfo(
                        rs.getInt("type_id"),
                        rs.getString("name"),
                        rs.getString("group_name"),
                        rs.getString("category_name"),
                        rs.getDouble("volume")));
    }

    public Set<Integer> findExistingIds(Collection<Integer> typeIds) {
        Set<Integer> result = new HashSet<>();
        Queries.eachOf(database, "SELECT type_id FROM type_cache WHERE type_id IN (%s)", "the saved types", typeIds,
                rs -> result.add(rs.getInt("type_id")));
        return result;
    }

    public void upsert(TypeInfo type, Integer groupId, Integer categoryId) {
        String sql = """
                INSERT INTO type_cache(type_id, name, group_id, group_name, category_id, category_name, volume, cached_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(type_id) DO UPDATE SET
                  name = excluded.name,
                  group_id = excluded.group_id,
                  group_name = excluded.group_name,
                  category_id = excluded.category_id,
                  category_name = excluded.category_name,
                  volume = excluded.volume,
                  cached_at = excluded.cached_at
                """;
        Queries.save(database, sql, "Failed to upsert type_cache for " + type.typeId(), ps -> {
            ps.setInt(1, type.typeId());
            ps.setString(2, type.name());
            JdbcUtil.setNullable(ps, 3, groupId);
            ps.setString(4, type.groupName());
            JdbcUtil.setNullable(ps, 5, categoryId);
            ps.setString(6, type.categoryName());
            ps.setDouble(7, type.volume());
            ps.setString(8, Instant.now().toString());
        });
    }

    public List<Integer> listAllTypeIds() {
        return Queries.list(database, "SELECT type_id FROM type_cache", "the saved types",
                rs -> rs.getInt("type_id"));
    }
}
