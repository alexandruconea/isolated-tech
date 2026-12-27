package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.SkillPointFilter;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Map;

public final class SkillPointFilterDao {

    private final Database database;

    public SkillPointFilterDao(Database database) {
        this.database = database;
    }

    public SkillPointFilter find(long characterId) {
        return Queries.first(database,
                "SELECT enabled, minimum_sp FROM tracker_skill_point_filter WHERE character_id = ?",
                "the skill point filter of character " + characterId, ps -> ps.setLong(1, characterId),
                SkillPointFilterDao::filter).orElse(SkillPointFilter.AT_FIRST);
    }

    public Map<Long, SkillPointFilter> byCharacter() {
        return Queries.map(database, "SELECT character_id, enabled, minimum_sp FROM tracker_skill_point_filter",
                "the skill point filters", rs -> rs.getLong("character_id"), SkillPointFilterDao::filter);
    }

    private static SkillPointFilter filter(ResultSet rs) throws SQLException {
        return new SkillPointFilter(rs.getInt("enabled") != 0, rs.getLong("minimum_sp"));
    }

    public void save(Map<Long, SkillPointFilter> byCharacter) {
        String sql = """
                INSERT INTO tracker_skill_point_filter(character_id, enabled, minimum_sp)
                VALUES (?, ?, ?)
                ON CONFLICT(character_id) DO UPDATE SET
                  enabled = excluded.enabled,
                  minimum_sp = excluded.minimum_sp
                """;
        database.transaction("Failed to save the skill point filters",
                connection -> Queries.saveAll(connection, sql, byCharacter.entrySet(), (ps, filter) -> {
                    ps.setLong(1, filter.getKey());
                    ps.setInt(2, filter.getValue().enabled() ? 1 : 0);
                    ps.setLong(3, filter.getValue().minimumSp());
                }));
    }
}
