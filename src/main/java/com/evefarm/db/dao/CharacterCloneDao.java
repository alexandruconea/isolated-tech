package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.CharacterClones;
import com.evefarm.util.DateUtil;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.util.ArrayList;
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
                setLong(ps, 2, clones.homeLocationId());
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
                    setLong(ps, 3, each.locationId());
                    ps.setString(4, each.name());
                    ps.setString(5, each.implants().stream().map(String::valueOf).collect(Collectors.joining(",")));
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public Optional<CharacterClones> find(long characterId) {
        synchronized (database) {
            try (PreparedStatement state = database.connection().prepareStatement(
                    "SELECT home_location_id, last_clone_jump_date, updated_at FROM character_clones "
                            + "WHERE character_id = ?");
                 PreparedStatement clones = database.connection().prepareStatement(
                         "SELECT jump_clone_id, location_id, name, implants FROM character_clone "
                                 + "WHERE character_id = ? ORDER BY jump_clone_id")) {
                state.setLong(1, characterId);
                clones.setLong(1, characterId);
                try (ResultSet rs = state.executeQuery(); ResultSet rows = clones.executeQuery()) {
                    if (!rs.next()) {
                        return Optional.empty();
                    }
                    List<CharacterClones.Clone> list = new ArrayList<>();
                    while (rows.next()) {
                        list.add(new CharacterClones.Clone(rows.getLong("jump_clone_id"),
                                JdbcUtil.getNullableLong(rows, "location_id"), rows.getString("name"),
                                implants(rows.getString("implants"))));
                    }
                    return Optional.of(new CharacterClones(characterId,
                            JdbcUtil.getNullableLong(rs, "home_location_id"),
                            DateUtil.parseInstant(rs.getString("last_clone_jump_date")).orElse(null),
                            DateUtil.parseInstant(rs.getString("updated_at")).orElse(null), list));
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to read the clones of character " + characterId, e);
            }
        }
    }

    public OptionalInt slot(int typeId) {
        synchronized (database) {
            try (PreparedStatement ps = database.connection().prepareStatement(
                    "SELECT slot FROM implant_slot WHERE type_id = ?")) {
                ps.setInt(1, typeId);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? OptionalInt.of(rs.getInt(1)) : OptionalInt.empty();
                }
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to read the slot of implant " + typeId, e);
            }
        }
    }

    public void saveSlot(int typeId, int slot) {
        synchronized (database) {
            try (PreparedStatement ps = database.connection().prepareStatement(
                    "INSERT OR REPLACE INTO implant_slot(type_id, slot) VALUES (?, ?)")) {
                ps.setInt(1, typeId);
                ps.setInt(2, slot);
                ps.executeUpdate();
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to save the slot of implant " + typeId, e);
            }
        }
    }

    private static List<Integer> implants(String joined) {
        return joined == null || joined.isBlank() ? List.of()
                : Arrays.stream(joined.split(",")).map(Integer::valueOf).toList();
    }

    private static void setLong(PreparedStatement ps, int index, Long value) throws SQLException {
        if (value == null) {
            ps.setNull(index, Types.INTEGER);
        } else {
            ps.setLong(index, value);
        }
    }
}
