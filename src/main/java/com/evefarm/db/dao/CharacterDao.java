package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.EveCharacter;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public final class CharacterDao {

    private final Database database;

    public CharacterDao(Database database) {
        this.database = database;
    }

    public void upsert(long characterId, String characterName, List<String> scopes, String ownerHash) {
        String sql = """
                INSERT INTO characters(character_id, character_name, scopes, added_at, enabled, owner_hash)
                VALUES (?, ?, ?, ?, 1, ?)
                ON CONFLICT(character_id) DO UPDATE SET
                  character_name = excluded.character_name,
                  scopes = excluded.scopes,
                  owner_hash = excluded.owner_hash,
                  removed_at = NULL
                """;
        Queries.save(database, sql, "Failed to save character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, characterName);
            ps.setString(3, String.join(" ", scopes));
            ps.setString(4, Instant.now().toString());
            ps.setString(5, ownerHash);
        });
    }

    public Optional<String> findOwnerHash(long characterId) {
        return Queries.first(database,
                "SELECT owner_hash FROM characters WHERE character_id = ? AND removed_at IS NULL",
                "the owner of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> rs.getString("owner_hash"));
    }

    private static final List<String> CURRENT_STATE_TABLES = List.of(
            "tokens", "asset_current", "character_loyalty_points", "character_standings",
            "character_skill", "character_attributes", "order_competition", "character_blueprint",
            "location_refusal", "planet_colony", "character_clones", "character_clone");

    public Optional<String> remove(long characterId) {
        return database.transactionResult("Failed to remove character " + characterId, connection -> {
            Optional<String> sealedLogin = Queries.first(database,
                    "SELECT refresh_token FROM tokens WHERE character_id = ? AND status <> ?",
                    "the login of character " + characterId, ps -> {
                        ps.setLong(1, characterId);
                        ps.setString(2, TokenDao.LOGIN_REJECTED);
                    }, rs -> rs.getString("refresh_token"));
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE characters SET removed_at = ? WHERE character_id = ?")) {
                ps.setString(1, Instant.now().toString());
                ps.setLong(2, characterId);
                ps.executeUpdate();
            }
            for (String table : CURRENT_STATE_TABLES) {
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM " + table + " WHERE character_id = ?")) {
                    ps.setLong(1, characterId);
                    ps.executeUpdate();
                }
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "UPDATE loyalty_point_check SET next_read_at = NULL WHERE character_id = ?")) {
                ps.setLong(1, characterId);
                ps.executeUpdate();
            }
            return sealedLogin;
        });
    }

    public List<EveCharacter> listAll() {
        return Queries.list(database, "SELECT * FROM characters WHERE removed_at IS NULL ORDER BY character_name",
                "the characters", CharacterDao::character);
    }

    private static EveCharacter character(ResultSet rs) throws SQLException {
        String scopesRaw = rs.getString("scopes");
        List<String> scopes = scopesRaw == null || scopesRaw.isBlank()
                ? List.of()
                : List.of(scopesRaw.split(" "));
        return new EveCharacter(
                rs.getLong("character_id"),
                rs.getString("character_name"),
                scopes,
                Instant.parse(rs.getString("added_at"))
        );
    }
}
