package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.model.TokenRecord;
import com.evefarm.util.TokenCipher;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

public final class TokenDao {

    private static final Logger LOG = Logger.getLogger(TokenDao.class.getName());
    public static final String ACTIVE = "active";
    public static final String LOGIN_REJECTED = "needs_reauth";

    private final Database database;

    public TokenDao(Database database) {
        this.database = database;
    }

    public void saveLogin(long characterId, String refreshToken) {
        String sql = """
                INSERT INTO tokens(character_id, refresh_token, status, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(character_id) DO UPDATE SET
                  refresh_token = excluded.refresh_token,
                  access_token = NULL,
                  access_token_expires_at = NULL,
                  status = excluded.status,
                  updated_at = excluded.updated_at
                """;
        String sealed = TokenCipher.encrypt(refreshToken);
        database.durableTransaction("Failed to save the login of character " + characterId, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setLong(1, characterId);
                ps.setString(2, sealed);
                ps.setString(3, ACTIVE);
                ps.setString(4, Instant.now().toString());
                return ps.executeUpdate();
            }
        });
    }

    public boolean saveRefreshedLogin(long characterId, String refreshToken) {
        String sql = "UPDATE tokens SET refresh_token = ?, updated_at = ? WHERE character_id = ? AND status = ?";
        String sealed = TokenCipher.encrypt(refreshToken);
        String failure = "Failed to save the refreshed login of character " + characterId;
        return database.durableTransaction(failure, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setString(1, sealed);
                ps.setString(2, Instant.now().toString());
                ps.setLong(3, characterId);
                ps.setString(4, ACTIVE);
                return ps.executeUpdate() > 0;
            }
        });
    }

    public void markLoginRejected(long characterId) {
        Queries.save(database, "UPDATE tokens SET status = ?, updated_at = ? WHERE character_id = ?",
                "Failed to flag the login of character " + characterId, ps -> {
                    ps.setString(1, LOGIN_REJECTED);
                    ps.setString(2, Instant.now().toString());
                    ps.setLong(3, characterId);
                });
    }

    private record Saved(String refreshToken, boolean rejected) {
    }

    public Optional<TokenRecord> find(long characterId) {
        return Queries.first(database, "SELECT refresh_token, status FROM tokens WHERE character_id = ?",
                "the login of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> new Saved(rs.getString("refresh_token"), LOGIN_REJECTED.equals(rs.getString("status"))))
                .map(saved -> saved.rejected() ? TokenRecord.rejected()
                        : TokenRecord.active(TokenCipher.decrypt(saved.refreshToken())));
    }

    public boolean hasTokens() {
        return Queries.any(database, "SELECT 1 FROM tokens LIMIT 1", "the logins");
    }

    public Set<Long> characterIdsNeedingLogin() {
        String sql = """
                SELECT c.character_id, t.refresh_token, t.status
                FROM characters c LEFT JOIN tokens t ON t.character_id = c.character_id
                WHERE c.removed_at IS NULL
                """;
        Set<Long> characterIds = new HashSet<>();
        Map<Long, String> sealed = new HashMap<>();
        Queries.each(database, sql, "which characters need to log in again", rs -> {
            long characterId = rs.getLong("character_id");
            String refreshToken = rs.getString("refresh_token");
            if (refreshToken == null || LOGIN_REJECTED.equals(rs.getString("status"))) {
                characterIds.add(characterId);
            } else {
                sealed.put(characterId, refreshToken);
            }
        });
        sealed.forEach((characterId, refreshToken) -> {
            if (!TokenCipher.canReadHere(refreshToken)) {
                characterIds.add(characterId);
            }
        });
        return characterIds;
    }

    public void migrateLegacyPlaintextTokens() {
        if (!TokenCipher.isProtectionAvailable()) {
            LOG.warning("Secret storage is unavailable; legacy plaintext tokens will not be loaded or migrated");
            return;
        }
        Map<Long, String> plaintext = new HashMap<>();
        Queries.each(database, "SELECT character_id, refresh_token FROM tokens", "the saved logins", rs -> {
            String refreshToken = rs.getString("refresh_token");
            if (!TokenCipher.isEncrypted(refreshToken)) {
                plaintext.put(rs.getLong("character_id"), refreshToken);
            }
        });
        if (plaintext.isEmpty()) {
            return;
        }

        Map<Long, String> sealed = new HashMap<>();
        plaintext.forEach((characterId, refreshToken) -> sealed.put(characterId, TokenCipher.encrypt(refreshToken)));
        String sql = """
                UPDATE tokens SET refresh_token = ?, access_token = NULL, access_token_expires_at = NULL
                WHERE character_id = ?
                """;
        database.transaction("Failed to encrypt legacy plaintext tokens", connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                for (Map.Entry<Long, String> entry : sealed.entrySet()) {
                    ps.setString(1, entry.getValue());
                    ps.setLong(2, entry.getKey());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
        LOG.info("Encrypted " + sealed.size() + " legacy plaintext token row(s)");
    }
}
