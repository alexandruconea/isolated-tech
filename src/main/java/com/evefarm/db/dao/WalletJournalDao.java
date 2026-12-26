package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.JournalEntry;
import com.evefarm.model.JournalPayout;
import com.evefarm.model.JournalRow;
import com.evefarm.model.MissionAgent;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.util.List;
import java.util.Set;

public final class WalletJournalDao {

    private final Database database;

    public WalletJournalDao(Database database) {
        this.database = database;
    }

    public void saveForCharacter(long characterId, List<JournalEntry> entries) {
        String insertSql = """
                INSERT INTO wallet_journal_entry(
                  character_id, entry_id, date, ref_type, amount, balance, description, reason,
                  first_party_id, second_party_id, tax, tax_receiver_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(character_id, entry_id) DO UPDATE SET
                  date = excluded.date,
                  ref_type = excluded.ref_type,
                  amount = excluded.amount,
                  balance = excluded.balance,
                  description = excluded.description,
                  reason = excluded.reason,
                  first_party_id = excluded.first_party_id,
                  second_party_id = excluded.second_party_id,
                  tax = excluded.tax,
                  tax_receiver_id = excluded.tax_receiver_id
                """;
        database.transaction("Failed to save wallet journal for character " + characterId, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(insertSql)) {
                for (JournalEntry entry : entries) {
                    ps.setLong(1, characterId);
                    ps.setLong(2, entry.entryId());
                    ps.setString(3, entry.date());
                    ps.setString(4, entry.refType());
                    ps.setDouble(5, entry.amount());
                    ps.setDouble(6, entry.balance());
                    ps.setString(7, entry.description());
                    ps.setString(8, entry.reason());
                    JdbcUtil.setNullable(ps, 9, entry.firstPartyId());
                    JdbcUtil.setNullable(ps, 10, entry.secondPartyId());
                    ps.setDouble(11, entry.tax());
                    JdbcUtil.setNullable(ps, 12, entry.taxReceiverId());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public List<JournalRow> listRows() {
        String sql = """
                SELECT j.character_id, c.character_name, j.date, j.ref_type, j.amount, j.balance,
                       j.description, j.first_party_id, j.second_party_id,
                       CASE WHEN j.first_party_id IS NULL THEN NULL
                            ELSE COALESCE(fp.name, '#' || j.first_party_id) END AS first_party_name,
                       CASE WHEN j.second_party_id IS NULL THEN NULL
                            ELSE COALESCE(sp.name, '#' || j.second_party_id) END AS second_party_name,
                       fp.category AS first_party_category, sp.category AS second_party_category
                FROM wallet_journal_entry j
                JOIN characters c ON c.character_id = j.character_id
                LEFT JOIN entity_name_cache fp ON fp.entity_id = j.first_party_id
                LEFT JOIN entity_name_cache sp ON sp.entity_id = j.second_party_id
                WHERE c.removed_at IS NULL
                ORDER BY j.date DESC
                """;

        return Queries.list(database, sql, "the wallet journal", rs -> new JournalRow(
                rs.getLong("character_id"),
                rs.getString("character_name"),
                rs.getString("date"),
                rs.getString("ref_type"),
                rs.getDouble("amount"),
                rs.getDouble("balance"),
                rs.getString("description"),
                Queries.party(rs, "first_party"),
                Queries.party(rs, "second_party"),
                false));
    }

    public record DatedAmount(String date, double amount) {
    }

    public List<JournalPayout> findBountyPayouts(long characterId, Instant from, Instant to) {
        String sql = """
                SELECT date, amount, reason, description FROM wallet_journal_entry
                WHERE character_id = ? AND ref_type = 'bounty_prizes' AND date BETWEEN ? AND ?
                ORDER BY date
                """;
        return Queries.list(database, sql, "the bounty payouts of character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, from.toString());
            ps.setString(3, to.toString());
        }, rs -> new JournalPayout(Instant.parse(rs.getString("date")), rs.getDouble("amount"),
                rs.getString("reason"), rs.getString("description")));
    }

    public List<DatedAmount> findByRefType(long characterId, String refType) {
        String sql = "SELECT date, amount FROM wallet_journal_entry WHERE character_id = ? AND ref_type = ?";
        return Queries.list(database, sql, "the " + refType + " journal entries of character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, refType);
        }, rs -> new DatedAmount(rs.getString("date"), rs.getDouble("amount")));
    }

    public List<DatedAmount> findByRefTypes(long characterId, Set<String> refTypes, Instant since) {
        if (refTypes.isEmpty()) {
            return List.of();
        }
        String sql = "SELECT date, amount FROM wallet_journal_entry WHERE character_id = ? AND date >= ? "
                + "AND ref_type IN (" + JdbcUtil.placeholders(refTypes.size()) + ") ORDER BY date";
        return Queries.list(database, sql, "the " + refTypes + " journal entries of character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, since.toString());
            JdbcUtil.setAll(ps, 3, refTypes);
        }, rs -> new DatedAmount(rs.getString("date"), rs.getDouble("amount")));
    }

    public List<String> planetaryTaxes(long characterId) {
        return Queries.list(database, """
                SELECT DISTINCT COALESCE(NULLIF(reason, ''), description) AS planet
                FROM wallet_journal_entry
                WHERE character_id = ? AND ref_type IN ('planetary_export_tax', 'planetary_import_tax')
                  AND planet IS NOT NULL
                """, "the planetary taxes of " + characterId, ps -> ps.setLong(1, characterId),
                rs -> rs.getString("planet"));
    }

    public record MissionIncomeEntry(long characterId, String characterName, Instant date, String refType,
                                     double amount, String reason, String agentName) {
    }

    public List<MissionIncomeEntry> findMissionIncome() {
        return findMissionIncome(Instant.EPOCH);
    }

    public List<MissionIncomeEntry> findMissionIncome(Instant since) {
        String sql = """
                SELECT j.character_id, c.character_name, j.date, j.ref_type, j.amount, j.reason,
                       CASE WHEN j.ref_type = 'bounty_prizes' OR j.first_party_id IS NULL THEN NULL
                            ELSE COALESCE(e.name, 'Agent #' || j.first_party_id) END AS agent_name
                FROM wallet_journal_entry j
                JOIN characters c ON c.character_id = j.character_id
                LEFT JOIN entity_name_cache e ON e.entity_id = j.first_party_id
                WHERE c.removed_at IS NULL
                  AND j.ref_type IN ('agent_mission_reward', 'agent_mission_time_bonus_reward', 'bounty_prizes')
                  AND j.date >= ?
                ORDER BY j.date
                """;
        return Queries.list(database, sql, "the mission income", ps -> ps.setString(1, since.toString()),
                rs -> new MissionIncomeEntry(rs.getLong("character_id"), rs.getString("character_name"),
                        Instant.parse(rs.getString("date")), rs.getString("ref_type"), rs.getDouble("amount"),
                        rs.getString("reason"), rs.getString("agent_name")));
    }

    public List<MissionAgent> findMissionAgents() {
        String sql = """
                SELECT DISTINCT j.first_party_id AS agent_id,
                       COALESCE(e.name, 'Agent #' || j.first_party_id) AS agent_name,
                       a.corporation_id, a.corporation_name, a.faction_id, a.faction_name
                FROM wallet_journal_entry j
                LEFT JOIN entity_name_cache e ON e.entity_id = j.first_party_id
                LEFT JOIN sde_agent a ON a.agent_id = j.first_party_id
                WHERE j.ref_type IN ('agent_mission_reward', 'agent_mission_time_bonus_reward')
                  AND j.first_party_id IS NOT NULL
                ORDER BY j.first_party_id
                """;
        return Queries.list(database, sql, "the mission agents", rs -> new MissionAgent(rs.getLong("agent_id"),
                rs.getString("agent_name"), JdbcUtil.getNullableLong(rs, "corporation_id"),
                rs.getString("corporation_name"), JdbcUtil.getNullableLong(rs, "faction_id"),
                rs.getString("faction_name")));
    }

    public record LpStorePayment(long characterId, long entryId, Instant date, double amount, long corporationId) {
    }

    public List<LpStorePayment> findLpStorePayments() {
        String sql = """
                SELECT character_id, entry_id, date, amount, second_party_id
                FROM wallet_journal_entry
                WHERE ref_type = 'lp_store' AND amount < 0 AND second_party_id IS NOT NULL
                ORDER BY date
                """;
        return Queries.list(database, sql, "the LP Store payments", rs -> new LpStorePayment(
                rs.getLong("character_id"), rs.getLong("entry_id"), Instant.parse(rs.getString("date")),
                -rs.getDouble("amount"), rs.getLong("second_party_id")));
    }
}
