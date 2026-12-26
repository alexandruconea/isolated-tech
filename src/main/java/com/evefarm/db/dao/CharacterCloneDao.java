package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.CharacterClones;
import com.evefarm.util.DateUtil;

import java.sql.PreparedStatement;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.stream.Collectors;

public final class CharacterCloneDao {

    private final Database database;

    public CharacterCloneDao(Database database) {
        this.database = database;
    }

    public void save(CharacterClones clones) {
        String state = """
                INSERT OR REPLACE INTO character_clones(character_id, home_location_id, last_clone_jump_date,
                                                        updated_at)
                VALUES (?, ?, ?, ?)
                """;
        String clone = """
                INSERT OR REPLACE INTO character_clone(character_id, jump_clone_id, location_id, name, implants)
                VALUES (?, ?, ?, ?, ?)
                """;
        database.transaction("Failed to save the clones of character " + clones.characterId(), connection -> {
            try (PreparedStatement ps = connection.prepareStatement(state)) {
                ps.setLong(1, clones.characterId());
                JdbcUtil.setNullable(ps, 2, clones.homeLocationId());
                ps.setString(3, clones.lastCloneJump() == null ? null : clones.lastCloneJump().toString());
                ps.setString(4, clones.updated().toString());
                ps.executeUpdate();
            }
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM character_clone WHERE character_id = ?")) {
                delete.setLong(1, clones.characterId());
                delete.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(clone)) {
                for (CharacterClones.Clone each : clones.clones()) {
                    ps.setLong(1, clones.characterId());
                    ps.setLong(2, each.cloneId());
                    JdbcUtil.setNullable(ps, 3, each.locationId());
                    ps.setString(4, each.name());
                    ps.setString(5, each.implants().stream().map(String::valueOf).collect(Collectors.joining(",")));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public Optional<CharacterClones> find(long characterId) {
        String what = "the clones of character " + characterId;
        return database.read(what, ignored -> {
            List<CharacterClones.Clone> clones = Queries.list(database, """
                    SELECT jump_clone_id, location_id, name, implants FROM character_clone
                    WHERE character_id = ? ORDER BY jump_clone_id
                    """, what, ps -> ps.setLong(1, characterId), rs -> new CharacterClones.Clone(
                    rs.getLong("jump_clone_id"), JdbcUtil.getNullableLong(rs, "location_id"), rs.getString("name"),
                    implants(rs.getString("implants"))));
            return Queries.first(database, """
                    SELECT home_location_id, last_clone_jump_date, updated_at FROM character_clones
                    WHERE character_id = ?
                    """, what, ps -> ps.setLong(1, characterId), rs -> new CharacterClones(characterId,
                    JdbcUtil.getNullableLong(rs, "home_location_id"),
                    DateUtil.parseInstant(rs.getString("last_clone_jump_date")).orElse(null),
                    DateUtil.parseInstant(rs.getString("updated_at")).orElse(null), clones));
        });
    }

    public OptionalInt slot(int typeId) {
        return Queries.first(database, "SELECT slot FROM implant_slot WHERE type_id = ?",
                "the slot of implant " + typeId, ps -> ps.setInt(1, typeId), rs -> OptionalInt.of(rs.getInt(1)))
                .orElse(OptionalInt.empty());
    }

    public void saveSlot(int typeId, int slot) {
        Queries.save(database, "INSERT OR REPLACE INTO implant_slot(type_id, slot) VALUES (?, ?)",
                "Failed to save the slot of implant " + typeId, ps -> {
                    ps.setInt(1, typeId);
                    ps.setInt(2, slot);
                });
    }

    private static List<Integer> implants(String joined) {
        return joined == null || joined.isBlank() ? List.of()
                : Arrays.stream(joined.split(",")).map(Integer::valueOf).toList();
    }
}
