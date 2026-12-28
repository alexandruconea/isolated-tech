package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.CharacterAttributes;

import java.time.Instant;
import java.util.Optional;

public final class ImplantBonusDao {

    private final Database database;

    public ImplantBonusDao(Database database) {
        this.database = database;
    }

    public Optional<CharacterAttributes> find(int typeId) {
        String sql = "SELECT charisma, intelligence, memory, perception, willpower FROM implant_attribute_bonus "
                + "WHERE type_id = ?";
        return Queries.first(database, sql, "the bonus of implant " + typeId, ps -> ps.setInt(1, typeId),
                rs -> new CharacterAttributes(rs.getInt("charisma"), rs.getInt("intelligence"),
                        rs.getInt("memory"), rs.getInt("perception"), rs.getInt("willpower")));
    }

    public void save(int typeId, CharacterAttributes bonus) {
        String sql = """
                INSERT OR REPLACE INTO implant_attribute_bonus(type_id, charisma, intelligence, memory,
                                                                perception, willpower, cached_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        Queries.save(database, sql, "Failed to save the bonus of implant " + typeId, ps -> {
            ps.setInt(1, typeId);
            ps.setInt(2, bonus.charisma());
            ps.setInt(3, bonus.intelligence());
            ps.setInt(4, bonus.memory());
            ps.setInt(5, bonus.perception());
            ps.setInt(6, bonus.willpower());
            ps.setString(7, Instant.now().toString());
        });
    }
}
