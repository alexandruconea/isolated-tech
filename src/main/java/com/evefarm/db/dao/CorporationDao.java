package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.AssetEntry;
import com.evefarm.model.AssetRow;
import com.evefarm.model.Corporation;
import com.evefarm.model.CorporationAccess;
import com.evefarm.model.JournalEntry;
import com.evefarm.model.JournalRow;
import com.evefarm.model.TransactionEntry;
import com.evefarm.model.TransactionRow;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public final class CorporationDao {

    public static final String HANGAR = "hangar";
    public static final String WALLET = "wallet";
    private static final String MASTER_WALLET = "Master Wallet";

    private final Database database;

    public CorporationDao(Database database) {
        this.database = database;
    }

    public void saveCorporation(Corporation corporation) {
        String sql = """
                INSERT INTO corporation(corporation_id, name, ticker) VALUES (?, ?, ?)
                ON CONFLICT(corporation_id) DO UPDATE SET name = excluded.name, ticker = excluded.ticker
                """;
        database.transaction("Failed to save corporation " + corporation.corporationId(), connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setLong(1, corporation.corporationId());
                ps.setString(2, corporation.name());
                ps.setString(3, corporation.ticker());
                ps.executeUpdate();
            }
        });
    }

    public List<Corporation> listCorporations() {
        String sql = "SELECT corporation_id, name, ticker FROM corporation ORDER BY name";
        return Queries.list(database, sql, "the corporations", rs -> new Corporation(rs.getLong("corporation_id"),
                rs.getString("name"), rs.getString("ticker")));
    }

    public void saveAccess(CorporationAccess access) {
        String sql = """
                INSERT INTO corporation_access(character_id, corporation_id, roles, checked_at) VALUES (?, ?, ?, ?)
                ON CONFLICT(character_id) DO UPDATE SET
                  corporation_id = excluded.corporation_id, roles = excluded.roles, checked_at = excluded.checked_at
                """;
        database.transaction("Failed to save the corporation roles of " + access.characterId(), connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                ps.setLong(1, access.characterId());
                ps.setLong(2, access.corporationId());
                ps.setString(3, String.join(",", access.roles()));
                ps.setString(4, access.checkedAt().toString());
                ps.executeUpdate();
            }
        });
    }

    public List<CorporationAccess> listAccess() {
        String sql = """
                SELECT a.character_id, a.corporation_id, a.roles, a.checked_at FROM corporation_access a
                JOIN characters c ON c.character_id = a.character_id
                WHERE c.removed_at IS NULL
                """;
        return Queries.list(database, sql, "the corporation roles", rs -> new CorporationAccess(
                rs.getLong("character_id"), rs.getLong("corporation_id"), roles(rs.getString("roles")),
                Instant.parse(rs.getString("checked_at"))));
    }

    public void saveDivisions(long corporationId, String kind, Map<Integer, String> names) {
        database.transaction("Failed to save the divisions of corporation " + corporationId, connection -> {
            try (PreparedStatement del = connection.prepareStatement(
                    "DELETE FROM corporation_division WHERE corporation_id = ? AND kind = ?")) {
                del.setLong(1, corporationId);
                del.setString(2, kind);
                del.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO corporation_division(corporation_id, kind, division, name) VALUES (?, ?, ?, ?)")) {
                for (Map.Entry<Integer, String> division : names.entrySet()) {
                    ps.setLong(1, corporationId);
                    ps.setString(2, kind);
                    ps.setInt(3, division.getKey());
                    ps.setString(4, division.getValue());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public static String walletName(int division, String name) {
        if (name != null && !name.isBlank()) {
            return name;
        }
        return division == 1 ? MASTER_WALLET : "Wallet " + division;
    }

    public void saveWallets(long corporationId, Map<Integer, Double> balances) {
        String now = Instant.now().toString();
        database.transaction("Failed to save the wallets of corporation " + corporationId, connection -> {
            try (PreparedStatement del = connection.prepareStatement(
                    "DELETE FROM corporation_wallet WHERE corporation_id = ?")) {
                del.setLong(1, corporationId);
                del.executeUpdate();
            }
            try (PreparedStatement ps = connection.prepareStatement("INSERT INTO corporation_wallet(corporation_id, "
                    + "division, balance, updated_at) VALUES (?, ?, ?, ?)")) {
                for (Map.Entry<Integer, Double> wallet : balances.entrySet()) {
                    ps.setLong(1, corporationId);
                    ps.setInt(2, wallet.getKey());
                    ps.setDouble(3, wallet.getValue());
                    ps.setString(4, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public void saveJournal(long corporationId, int division, List<JournalEntry> entries) {
        String sql = """
                INSERT INTO corporation_journal(
                  corporation_id, entry_id, date, ref_type, amount, balance, description, reason,
                  first_party_id, second_party_id, division)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(corporation_id, division, entry_id) DO UPDATE SET
                  date = excluded.date, ref_type = excluded.ref_type, amount = excluded.amount,
                  balance = excluded.balance, description = excluded.description, reason = excluded.reason,
                  first_party_id = excluded.first_party_id, second_party_id = excluded.second_party_id
                """;
        database.transaction("Failed to save the journal of corporation " + corporationId, connection ->
                Queries.saveAll(connection, sql, entries, (ps, entry) -> {
                    WalletJournalDao.bind(ps, corporationId, entry);
                    ps.setInt(11, division);
                }));
    }

    public void saveTransactions(long corporationId, int division, List<TransactionEntry> entries) {
        String sql = """
                INSERT INTO corporation_transaction(
                  corporation_id, transaction_id, date, type_id, quantity, price, client_id,
                  location_id, is_buy, journal_ref_id, division)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(corporation_id, division, transaction_id) DO NOTHING
                """;
        database.transaction("Failed to save the transactions of corporation " + corporationId, connection ->
                Queries.saveAll(connection, sql, entries, (ps, entry) -> {
                    WalletTransactionDao.bind(ps, corporationId, entry);
                    ps.setInt(11, division);
                }));
    }

    public void replaceAssets(long corporationId, List<AssetEntry> entries) {
        String now = Instant.now().toString();
        database.transaction("Failed to replace the assets of corporation " + corporationId, connection ->
                AssetDao.replace(connection, "corporation_asset", "corporation_id", corporationId, entries, now));
    }

    public Map<Long, String> assetNames(long corporationId) {
        return Queries.map(database,
                "SELECT item_id, name FROM corporation_asset WHERE corporation_id = ? AND name IS NOT NULL",
                "the asset names of corporation " + corporationId, ps -> ps.setLong(1, corporationId),
                rs -> rs.getLong("item_id"), rs -> rs.getString("name"));
    }

    public double assetsValue(long corporationId) {
        return Queries.sum(database,
                "SELECT COALESCE(SUM(total_value), 0) FROM corporation_asset WHERE corporation_id = ?", corporationId);
    }

    public boolean hasWallets(long corporationId) {
        return Queries.sum(database, "SELECT COUNT(*) FROM corporation_wallet WHERE corporation_id = ?",
                corporationId) > 0;
    }

    public double walletsValue(long corporationId) {
        return Queries.sum(database,
                "SELECT COALESCE(SUM(balance), 0) FROM corporation_wallet WHERE corporation_id = ?", corporationId);
    }

    public List<AssetRow> listAssetRows() {
        return assetRows(null, null, false);
    }

    public Optional<AssetRow> mostValuable(long corporationId, String categoryName) {
        return assetRows(corporationId, categoryName, true).stream().findFirst();
    }

    private List<AssetRow> assetRows(Long corporationId, String categoryName, boolean mostValuableOnly) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.item_id, a.corporation_id, co.name AS corporation_name, co.ticker, a.type_id,
                       COALESCE(t.name, 'Type #' || a.type_id)
                           || CASE WHEN a.is_blueprint_copy = 1 THEN ' (Blueprint Copy)' ELSE '' END AS type_name,
                       t.group_name, t.category_name, a.quantity, a.container_name,
                       CASE WHEN a.location_flag LIKE 'CorpSAG%%'
                            THEN 'Hangar ' || substr(a.location_flag, 8) || COALESCE(': ' || d.name, '')
                            ELSE a.location_flag END AS location_flag,
                       a.is_singleton, t.volume, a.unit_price, a.total_value,
                       %s
                FROM corporation_asset a
                JOIN corporation co ON co.corporation_id = a.corporation_id
                LEFT JOIN type_cache t ON t.type_id = a.type_id
                LEFT JOIN corporation_division d ON d.corporation_id = a.corporation_id AND d.kind = 'hangar'
                     AND a.location_flag LIKE 'CorpSAG%%' AND d.division = CAST(substr(a.location_flag, 8) AS INTEGER)
                %s
                WHERE 1 = 1
                """.formatted(Queries.PLACE_COLUMNS, Queries.PLACE_TABLES));
        if (corporationId != null) {
            sql.append(" AND a.corporation_id = ?");
        }
        if (categoryName != null) {
            sql.append(" AND t.category_name = ?");
        }
        sql.append(mostValuableOnly ? " ORDER BY a.unit_price DESC, a.total_value DESC LIMIT 1"
                : " ORDER BY a.total_value DESC");
        Map<Long, AssetRow.Place> places = new HashMap<>();
        return Queries.list(database, sql.toString(), "the corporation assets", ps -> {
            int index = 1;
            if (corporationId != null) {
                ps.setLong(index++, corporationId);
            }
            if (categoryName != null) {
                ps.setString(index, categoryName);
            }
        }, rs -> AssetDao.row(rs, Owner.corporation(rs), places));
    }

    public record Amount(Instant date, double amount) {
    }

    public Optional<Instant> lastRead(long corporationId) {
        return Queries.first(database, """
                SELECT MAX(at) FROM (
                  SELECT MAX(updated_at) AS at FROM corporation_wallet WHERE corporation_id = ?1
                  UNION ALL SELECT MAX(fetched_at) FROM corporation_asset WHERE corporation_id = ?1
                  UNION ALL SELECT MAX(fetched_at) FROM corporation_market_order WHERE corporation_id = ?1)
                """, "when corporation " + corporationId + " was last read",
                ps -> ps.setLong(1, corporationId), rs -> rs.getString(1)).map(Instant::parse);
    }

    public List<Amount> findJournal(Set<Long> corporationIds, Set<String> refTypes, Instant since) {
        if (corporationIds.isEmpty() || refTypes.isEmpty()) {
            return List.of();
        }
        return Queries.list(database, "SELECT date, amount FROM corporation_journal "
                        + "WHERE corporation_id IN (" + JdbcUtil.placeholders(corporationIds.size())
                        + ") AND ref_type IN (" + JdbcUtil.placeholders(refTypes.size())
                        + ") AND date >= ? ORDER BY date",
                "the corporation journal", ps -> {
                    int index = JdbcUtil.setAll(ps, 1, corporationIds);
                    index = JdbcUtil.setAll(ps, index, refTypes);
                    ps.setString(index, since.toString());
                }, rs -> new Amount(Instant.parse(rs.getString("date")), rs.getDouble("amount")));
    }

    public List<Amount> findTrades(Set<Long> corporationIds, Instant since) {
        if (corporationIds.isEmpty()) {
            return List.of();
        }
        return Queries.list(database, "SELECT date, quantity, price, is_buy FROM corporation_transaction "
                        + "WHERE corporation_id IN (" + JdbcUtil.placeholders(corporationIds.size())
                        + ") AND date >= ? ORDER BY date",
                "the corporation transactions",
                ps -> ps.setString(JdbcUtil.setAll(ps, 1, corporationIds), since.toString()), rs -> {
                    double value = rs.getLong("quantity") * rs.getDouble("price");
                    return new Amount(Instant.parse(rs.getString("date")), rs.getInt("is_buy") != 0 ? -value : value);
                });
    }

    public List<JournalRow> listJournalRows() {
        String sql = """
                SELECT j.corporation_id, co.name AS corporation_name, co.ticker, j.division, d.name AS division_name,
                       j.date, j.ref_type, j.amount, j.balance, j.description, j.first_party_id, j.second_party_id,
                       CASE WHEN j.first_party_id IS NULL THEN NULL
                            ELSE COALESCE(fp.name, '#' || j.first_party_id) END AS first_party_name,
                       CASE WHEN j.second_party_id IS NULL THEN NULL
                            ELSE COALESCE(sp.name, '#' || j.second_party_id) END AS second_party_name,
                       fp.category AS first_party_category, sp.category AS second_party_category
                FROM corporation_journal j
                JOIN corporation co ON co.corporation_id = j.corporation_id
                LEFT JOIN corporation_division d ON d.corporation_id = j.corporation_id AND d.kind = 'wallet'
                     AND d.division = j.division
                LEFT JOIN entity_name_cache fp ON fp.entity_id = j.first_party_id
                LEFT JOIN entity_name_cache sp ON sp.entity_id = j.second_party_id
                ORDER BY j.date DESC
                """;
        return Queries.list(database, sql, "the corporation journal", rs -> WalletJournalDao.row(rs, wallet(rs)));
    }

    public List<TransactionRow> listTransactionRows() {
        String sql = """
                SELECT t.corporation_id, co.name AS corporation_name, co.ticker, t.division, d.name AS division_name,
                       t.date, t.type_id, COALESCE(ty.name, 'Type #' || t.type_id) AS type_name, ty.group_name,
                       t.quantity, t.price,
                       CASE WHEN t.client_id IS NULL THEN NULL
                            ELSE COALESCE(en.name, '#' || t.client_id) END AS client_name,
                       t.client_id, en.category AS client_category,
                       COALESCE(l.name, 'Location #' || t.location_id) AS location_name, t.is_buy
                FROM corporation_transaction t
                JOIN corporation co ON co.corporation_id = t.corporation_id
                LEFT JOIN corporation_division d ON d.corporation_id = t.corporation_id AND d.kind = 'wallet'
                     AND d.division = t.division
                LEFT JOIN type_cache ty ON ty.type_id = t.type_id
                LEFT JOIN location_cache l ON l.location_id = t.location_id
                LEFT JOIN entity_name_cache en ON en.entity_id = t.client_id
                ORDER BY t.date DESC
                """;
        return Queries.list(database, sql, "the corporation transactions",
                rs -> WalletTransactionDao.row(rs, wallet(rs)));
    }

    private static Owner wallet(ResultSet rs) throws SQLException {
        return Owner.corporation(rs).and(walletName(rs.getInt("division"), rs.getString("division_name")));
    }

    private static List<String> roles(String text) {
        return text == null || text.isBlank() ? List.of() : Arrays.asList(text.split(","));
    }
}
