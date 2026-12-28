package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.CharacterAttributes;
import com.evefarm.model.CharacterSkills;
import com.evefarm.model.OwnedSkill;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

public final class CharacterSkillDao {

    private final Database database;

    public CharacterSkillDao(Database database) {
        this.database = database;
    }

    public void save(CharacterSkills skills) {
        database.transaction("Failed to save the skills of character " + skills.characterId(), connection -> {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM character_skill WHERE character_id = ?")) {
                delete.setLong(1, skills.characterId());
                delete.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO character_skill(character_id, skill_id, skillpoints, trained_level, active_level)
                    VALUES (?, ?, ?, ?, ?)
                    """)) {
                for (OwnedSkill skill : skills.skills()) {
                    insert.setLong(1, skills.characterId());
                    insert.setInt(2, skill.skillId());
                    insert.setLong(3, skill.skillPoints());
                    insert.setInt(4, skill.trainedLevel());
                    insert.setInt(5, skill.activeLevel());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            try (PreparedStatement attributes = connection.prepareStatement("""
                    INSERT OR REPLACE INTO character_attributes(character_id, charisma, intelligence, memory,
                        perception, willpower, implant_ids, total_sp, unallocated_sp, bonus_remaps,
                        last_remap_date, remap_cooldown_date, fetched_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)) {
                CharacterAttributes values = skills.attributes();
                attributes.setLong(1, skills.characterId());
                attributes.setInt(2, values.charisma());
                attributes.setInt(3, values.intelligence());
                attributes.setInt(4, values.memory());
                attributes.setInt(5, values.perception());
                attributes.setInt(6, values.willpower());
                attributes.setString(7, skills.implants().stream().map(String::valueOf)
                        .collect(Collectors.joining(",")));
                attributes.setLong(8, skills.totalSp());
                attributes.setLong(9, skills.unallocatedSp());
                JdbcUtil.setNullable(attributes, 10, skills.bonusRemaps());
                attributes.setString(11, skills.lastRemapDate());
                attributes.setString(12, skills.remapCooldownDate());
                attributes.setString(13, skills.fetchedAt());
                attributes.executeUpdate();
            }
        });
    }

    public Map<Long, Map<Integer, Integer>> activeLevels() {
        Map<Long, Map<Integer, Integer>> levels = new HashMap<>();
        Queries.each(database, "SELECT character_id, skill_id, active_level FROM character_skill",
                "the skill levels of the characters",
                rs -> levels.computeIfAbsent(rs.getLong("character_id"), id -> new HashMap<>())
                        .put(rs.getInt("skill_id"), rs.getInt("active_level")));
        return levels;
    }

    public Optional<CharacterSkills> find(long characterId) {
        String what = "the skills of character " + characterId;
        return database.read(what, ignored -> {
            List<OwnedSkill> owned = Queries.list(database, """
                    SELECT skill_id, skillpoints, trained_level, active_level FROM character_skill
                    WHERE character_id = ?
                    """, what, ps -> ps.setLong(1, characterId), rs -> new OwnedSkill(rs.getInt("skill_id"),
                    rs.getLong("skillpoints"), rs.getInt("trained_level"), rs.getInt("active_level")));
            return Queries.first(database, "SELECT * FROM character_attributes WHERE character_id = ?", what,
                    ps -> ps.setLong(1, characterId), rs -> skills(rs, characterId, owned));
        });
    }

    private static CharacterSkills skills(ResultSet rs, long characterId, List<OwnedSkill> owned)
            throws SQLException {
        String implantIds = rs.getString("implant_ids");
        List<Integer> implants = implantIds == null || implantIds.isBlank() ? List.of()
                : Arrays.stream(implantIds.split(",")).map(Integer::valueOf).toList();
        return new CharacterSkills(characterId, List.copyOf(owned),
                new CharacterAttributes(rs.getInt("charisma"), rs.getInt("intelligence"), rs.getInt("memory"),
                        rs.getInt("perception"), rs.getInt("willpower")),
                implants, rs.getLong("total_sp"), rs.getLong("unallocated_sp"),
                JdbcUtil.getNullableInt(rs, "bonus_remaps"), rs.getString("last_remap_date"),
                rs.getString("remap_cooldown_date"), rs.getString("fetched_at"));
    }
}
