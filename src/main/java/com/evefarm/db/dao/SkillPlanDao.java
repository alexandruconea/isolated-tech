package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.SkillPlan;
import com.evefarm.model.SkillPlanEntry;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class SkillPlanDao {

    private final Database database;

    public SkillPlanDao(Database database) {
        this.database = database;
    }

    public List<SkillPlan> listPlans(long characterId) {
        return Queries.list(database,
                "SELECT plan_id, name FROM skill_plan WHERE character_id = ? ORDER BY name COLLATE NOCASE",
                "the skill plans", ps -> ps.setLong(1, characterId),
                rs -> new SkillPlan(rs.getLong("plan_id"), characterId, rs.getString("name")));
    }

    public SkillPlan create(long characterId, String name) {
        return saveName(name, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO skill_plan(character_id, name, created_at) VALUES (?, ?, ?)",
                    Statement.RETURN_GENERATED_KEYS)) {
                ps.setLong(1, characterId);
                ps.setString(2, name);
                ps.setString(3, Instant.now().toString());
                ps.executeUpdate();
                try (ResultSet keys = ps.getGeneratedKeys()) {
                    keys.next();
                    return new SkillPlan(keys.getLong(1), characterId, name);
                }
            }
        });
    }

    public void rename(long planId, String name) {
        saveName(name, connection -> Queries.save(connection, "UPDATE skill_plan SET name = ? WHERE plan_id = ?",
                ps -> {
                    ps.setString(1, name);
                    ps.setLong(2, planId);
                }));
    }

    public void delete(long planId) {
        database.transaction("Failed to delete skill plan " + planId, connection -> {
            for (String sql : List.of("DELETE FROM skill_plan_entry WHERE plan_id = ?",
                    "DELETE FROM skill_plan WHERE plan_id = ?")) {
                try (PreparedStatement ps = connection.prepareStatement(sql)) {
                    ps.setLong(1, planId);
                    ps.executeUpdate();
                }
            }
        });
    }

    public List<SkillPlanEntry> entries(long planId) {
        return entries("p.plan_id = ?", planId).getOrDefault(planId, List.of());
    }

    public Map<Long, List<SkillPlanEntry>> entriesByPlan(long characterId) {
        return entries("p.character_id = ?", characterId);
    }

    private Map<Long, List<SkillPlanEntry>> entries(String which, long id) {
        Map<Long, List<SkillPlanEntry>> byPlan = new HashMap<>();
        Queries.each(database, "SELECT plan_id, skill_id, level, planned, notes FROM skill_plan_entry "
                + "JOIN skill_plan p USING (plan_id) WHERE " + which + " ORDER BY plan_id, position",
                "the skill plans", ps -> ps.setLong(1, id),
                rs -> byPlan.computeIfAbsent(rs.getLong("plan_id"), plan -> new ArrayList<>()).add(
                        new SkillPlanEntry(rs.getInt("skill_id"), rs.getInt("level"), rs.getInt("planned") != 0,
                                rs.getString("notes"))));
        return byPlan;
    }

    public void replaceEntries(long planId, List<SkillPlanEntry> entries) {
        database.transaction("Failed to save skill plan " + planId, connection -> {
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM skill_plan_entry WHERE plan_id = ?")) {
                delete.setLong(1, planId);
                delete.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement("""
                    INSERT INTO skill_plan_entry(plan_id, position, skill_id, level, planned, notes)
                    VALUES (?, ?, ?, ?, ?, ?)
                    """)) {
                for (int i = 0; i < entries.size(); i++) {
                    SkillPlanEntry entry = entries.get(i);
                    insert.setLong(1, planId);
                    insert.setInt(2, i);
                    insert.setInt(3, entry.skillId());
                    insert.setInt(4, entry.level());
                    insert.setInt(5, entry.planned() ? 1 : 0);
                    insert.setString(6, entry.notes());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
        });
    }

    private <T> T saveName(String name, Database.ResultWork<T> work) {
        try {
            return database.transactionResult("Failed to save the skill plan '" + name + "'", work);
        } catch (IllegalStateException e) {
            if (e.getCause() instanceof SQLException cause && cause.getMessage() != null
                    && cause.getMessage().contains("UNIQUE")) {
                throw new IllegalStateException("A plan named '" + name + "' already exists for this character",
                        cause);
            }
            throw e;
        }
    }
}
