package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.KillDayTypeRow;
import com.evefarm.model.KillEvent;
import com.evefarm.model.ParsedKill;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class KillDao {

    private final Database database;

    public KillDao(Database database) {
        this.database = database;
    }

    private record KillKey(Instant killedAt, String npcName) {
    }

    public void saveFromLog(long characterId, List<ParsedKill> kills) {
        String deleteSql = "DELETE FROM character_kills WHERE character_id = ? AND killed_at = ?";
        String insertSql = """
                INSERT INTO character_kills(
                  character_id, killed_at, npc_name, occurrence, faction_label, solar_system, bounty)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """;
        Map<KillKey, Integer> occurrences = new HashMap<>();
        database.transaction("Failed to save the kills of character " + characterId, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(deleteSql)) {
                for (Instant killedAt : kills.stream().map(ParsedKill::killedAt).distinct().toList()) {
                    ps.setLong(1, characterId);
                    ps.setString(2, killedAt.toString());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                for (ParsedKill kill : kills) {
                    int occurrence = occurrences.merge(new KillKey(kill.killedAt(), kill.npcName()), 1,
                            Integer::sum);
                    ps.setLong(1, characterId);
                    ps.setString(2, kill.killedAt().toString());
                    ps.setString(3, kill.npcName());
                    ps.setInt(4, occurrence);
                    ps.setString(5, kill.factionLabel());
                    ps.setString(6, kill.solarSystem());
                    JdbcUtil.setNullable(ps, 7, kill.bounty());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public record LogFileProgress(long size, int parserVersion) {
    }

    public Optional<LogFileProgress> findProgress(String fileName) {
        return Queries.first(database, "SELECT last_size, parser_version FROM kill_log_progress WHERE file_name = ?",
                "the log progress of " + fileName, ps -> ps.setString(1, fileName),
                rs -> new LogFileProgress(rs.getLong("last_size"), rs.getInt("parser_version")));
    }

    public void saveProgress(String fileName, long size, int parserVersion) {
        String sql = """
                INSERT INTO kill_log_progress(file_name, last_size, parser_version) VALUES (?, ?, ?)
                ON CONFLICT(file_name) DO UPDATE SET
                  last_size = excluded.last_size,
                  parser_version = excluded.parser_version
                """;
        Queries.save(database, sql, "Failed to save log progress for " + fileName, ps -> {
            ps.setString(1, fileName);
            ps.setLong(2, size);
            ps.setInt(3, parserVersion);
        });
    }

    public void clearLogProgress() {
        Queries.save(database, "DELETE FROM kill_log_progress", "Failed to reset log progress", ps -> {
        });
    }

    public Map<String, Long> countKillsByNpcName() {
        String sql = """
                SELECT k.npc_name, COUNT(*) AS kills
                FROM character_kills k
                JOIN characters c ON c.character_id = k.character_id
                WHERE c.removed_at IS NULL
                GROUP BY k.npc_name
                """;
        return Queries.map(database, sql, "the kills per NPC", rs -> rs.getString("npc_name"),
                rs -> rs.getLong("kills"));
    }

    public List<String> listDistinctFactions(Set<Long> characterIds) {
        if (characterIds.isEmpty()) {
            return List.of();
        }
        String placeholders = JdbcUtil.placeholders(characterIds.size());
        String sql = "SELECT DISTINCT faction_label FROM character_kills "
                + "WHERE character_id IN (" + placeholders + ") ORDER BY faction_label";
        return Queries.list(database, sql, "the factions killed", ps -> JdbcUtil.setAll(ps, 1, characterIds),
                rs -> rs.getString("faction_label"));
    }

    public List<String> listDistinctSystems(Set<Long> characterIds, Set<String> factionLabels) {
        if (characterIds.isEmpty() || factionLabels.isEmpty()) {
            return List.of();
        }
        String characterPlaceholders = JdbcUtil.placeholders(characterIds.size());
        String factionPlaceholders = JdbcUtil.placeholders(factionLabels.size());
        String sql = "SELECT DISTINCT COALESCE(solar_system, ?) AS system FROM character_kills "
                + "WHERE character_id IN (" + characterPlaceholders + ") "
                + "AND faction_label IN (" + factionPlaceholders + ") "
                + "ORDER BY system";
        return Queries.list(database, sql, "the systems with kills", ps -> {
            ps.setString(1, KillDayTypeRow.UNKNOWN_SYSTEM);
            JdbcUtil.setAll(ps, JdbcUtil.setAll(ps, 2, characterIds), factionLabels);
        }, rs -> rs.getString("system"));
    }

    public List<String> listDistinctNpcNames(Set<Long> characterIds, Set<String> factionLabels, String systemFilter) {
        if (characterIds.isEmpty() || factionLabels.isEmpty()) {
            return List.of();
        }
        String characterPlaceholders = JdbcUtil.placeholders(characterIds.size());
        String factionPlaceholders = JdbcUtil.placeholders(factionLabels.size());
        String sql = "SELECT DISTINCT npc_name FROM character_kills "
                + "WHERE character_id IN (" + characterPlaceholders + ") "
                + "AND faction_label IN (" + factionPlaceholders + ") "
                + systemFilterClause(systemFilter)
                + "ORDER BY npc_name";
        return Queries.list(database, sql, "the NPCs killed", ps -> {
            int index = JdbcUtil.setAll(ps, 1, characterIds);
            bindSystemFilter(ps, JdbcUtil.setAll(ps, index, factionLabels), systemFilter);
        }, rs -> rs.getString("npc_name"));
    }

    private static String systemFilterClause(String systemFilter) {
        if (systemFilter == null) {
            return "";
        }
        if (KillDayTypeRow.UNKNOWN_SYSTEM.equals(systemFilter)) {
            return "AND solar_system IS NULL ";
        }
        return "AND solar_system = ? ";
    }

    private static void bindSystemFilter(PreparedStatement ps, int index, String systemFilter) throws SQLException {
        if (systemFilter != null && !KillDayTypeRow.UNKNOWN_SYSTEM.equals(systemFilter)) {
            ps.setString(index, systemFilter);
        }
    }

    public List<KillDayTypeRow> listDayTypeRows(Set<Long> characterIds, Set<String> factionLabels,
                                                 Set<String> npcNames, String systemFilter,
                                                 Instant from, Instant to) {
        if (characterIds.isEmpty() || factionLabels.isEmpty() || npcNames.isEmpty()) {
            return List.of();
        }
        String characterPlaceholders = JdbcUtil.placeholders(characterIds.size());
        String factionPlaceholders = JdbcUtil.placeholders(factionLabels.size());
        String namePlaceholders = JdbcUtil.placeholders(npcNames.size());
        String sql = "SELECT npc_name, faction_label, solar_system, killed_at FROM character_kills "
                + "WHERE killed_at >= ? AND killed_at < ? "
                + "AND character_id IN (" + characterPlaceholders + ") "
                + "AND faction_label IN (" + factionPlaceholders + ") "
                + "AND npc_name IN (" + namePlaceholders + ") "
                + systemFilterClause(systemFilter);
        List<KillEvent> events = Queries.list(database, sql, "the kills per day", ps -> {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            int index = JdbcUtil.setAll(ps, 3, characterIds);
            index = JdbcUtil.setAll(ps, index, factionLabels);
            index = JdbcUtil.setAll(ps, index, npcNames);
            bindSystemFilter(ps, index, systemFilter);
        }, rs -> new KillEvent(Instant.parse(rs.getString("killed_at")).atZone(ZoneId.systemDefault()).toLocalDate(),
                rs.getString("faction_label"), rs.getString("npc_name"), rs.getString("solar_system")));
        return KillDayTypeRow.groupByDayTypeAndSystem(events);
    }
}
