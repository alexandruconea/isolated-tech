package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.SkillPointFilter;

public final class SkillPointFilterDao {

    private final Database database;

    public SkillPointFilterDao(Database database) {
        this.database = database;
    }

    public SkillPointFilter find(long characterId) {
        return Queries.first(database,
                "SELECT enabled, minimum_sp FROM tracker_skill_point_filter WHERE character_id = ?",
                "the skill point filter of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> new SkillPointFilter(rs.getInt("enabled") != 0, rs.getLong("minimum_sp")))
                .orElseGet(() -> new SkillPointFilter(true, 0));
    }

    public void upsert(long characterId, boolean enabled, long minimumSp) {
        String sql = """
                INSERT INTO tracker_skill_point_filter(character_id, enabled, minimum_sp)
                VALUES (?, ?, ?)
                ON CONFLICT(character_id) DO UPDATE SET
                  enabled = excluded.enabled,
                  minimum_sp = excluded.minimum_sp
                """;
        Queries.save(database, sql, "Failed to save skill point filter for character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setInt(2, enabled ? 1 : 0);
            ps.setLong(3, minimumSp);
        });
    }
}
