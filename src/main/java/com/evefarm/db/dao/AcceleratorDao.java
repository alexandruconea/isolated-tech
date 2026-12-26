package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.Accelerator;
import com.evefarm.model.CharacterAccelerator;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class AcceleratorDao {

    private final Database database;

    public AcceleratorDao(Database database) {
        this.database = database;
    }

    public void replaceCatalog(List<Accelerator> accelerators) {
        database.transaction("Failed to save the accelerator list", connection -> {
            try (Statement statement = connection.createStatement()) {
                statement.executeUpdate("DELETE FROM sde_accelerator");
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO sde_accelerator(type_id, name, bonus, duration_hours) VALUES (?, ?, ?, ?)")) {
                for (Accelerator accelerator : accelerators) {
                    ps.setInt(1, accelerator.typeId());
                    ps.setString(2, accelerator.name());
                    ps.setInt(3, accelerator.bonus());
                    ps.setDouble(4, accelerator.durationHours());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public List<Accelerator> catalog() {
        return Queries.list(database,
                "SELECT type_id, name, bonus, duration_hours FROM sde_accelerator ORDER BY type_id",
                "the accelerator list", rs -> new Accelerator(rs.getInt("type_id"), rs.getString("name"),
                        rs.getInt("bonus"), rs.getDouble("duration_hours")));
    }

    public Optional<CharacterAccelerator> find(long characterId) {
        return Queries.first(database, "SELECT * FROM character_accelerator WHERE character_id = ?",
                "the accelerator of character " + characterId, ps -> ps.setLong(1, characterId), rs -> {
                    String endsAt = rs.getString("ends_at");
                    return new CharacterAccelerator(characterId, JdbcUtil.getNullableInt(rs, "type_id"),
                            rs.getString("name"), rs.getInt("bonus"), Instant.parse(rs.getString("first_seen")),
                            endsAt == null ? null : Instant.parse(endsAt), rs.getInt("set_by_user") != 0);
                });
    }

    public void save(CharacterAccelerator accelerator) {
        String sql = """
                INSERT OR REPLACE INTO character_accelerator(character_id, type_id, name, bonus, first_seen,
                                                             ends_at, set_by_user)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        Queries.save(database, sql, "Failed to save the accelerator of character " + accelerator.characterId(), ps -> {
            ps.setLong(1, accelerator.characterId());
            JdbcUtil.setNullable(ps, 2, accelerator.typeId());
            ps.setString(3, accelerator.name());
            ps.setInt(4, accelerator.bonus());
            ps.setString(5, accelerator.firstSeen().toString());
            ps.setString(6, accelerator.endsAt() == null ? null : accelerator.endsAt().toString());
            ps.setInt(7, accelerator.setByUser() ? 1 : 0);
        });
    }

    public void delete(long characterId) {
        Queries.save(database, "DELETE FROM character_accelerator WHERE character_id = ?",
                "Failed to clear the accelerator of character " + characterId, ps -> ps.setLong(1, characterId));
    }
}
