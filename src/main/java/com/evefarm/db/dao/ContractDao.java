package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.ContractEntry;
import com.evefarm.model.ContractItemEntry;
import com.evefarm.model.ContractRow;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Optional;

public final class ContractDao {

    private static final String TABLE = "character_contract";
    private static final String OWNER = "character_id";
    private static final String ITEMS_SAVED = "saved";
    private static final String ITEMS_UNAVAILABLE = "unavailable";

    private final Database database;

    public ContractDao(Database database) {
        this.database = database;
    }

    public void saveForCharacter(long characterId, List<ContractEntry> entries) {
        database.transaction("Failed to save contracts for character " + characterId,
                connection -> save(connection, TABLE, OWNER, characterId, entries));
    }

    static void save(Connection connection, String table, String owner, long ownerId, List<ContractEntry> entries)
            throws SQLException {
        Queries.saveAll(connection, """
                INSERT INTO %1$s(
                  %2$s, contract_id, type, status, title, collateral, price, reward, volume,
                  date_issued, date_expired, date_completed, for_corporation, issuer_id, assignee_id,
                  acceptor_id, start_location_id, end_location_id)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(%2$s, contract_id) DO UPDATE SET
                  type = excluded.type, status = excluded.status, title = excluded.title,
                  collateral = excluded.collateral, price = excluded.price, reward = excluded.reward,
                  volume = excluded.volume, date_issued = excluded.date_issued,
                  date_expired = excluded.date_expired, date_completed = excluded.date_completed,
                  for_corporation = excluded.for_corporation, issuer_id = excluded.issuer_id,
                  assignee_id = excluded.assignee_id, acceptor_id = excluded.acceptor_id,
                  start_location_id = excluded.start_location_id, end_location_id = excluded.end_location_id
                """.formatted(table, owner), entries, (ps, entry) -> {
            ps.setLong(1, ownerId);
            ps.setLong(2, entry.contractId());
            ps.setString(3, entry.type());
            ps.setString(4, entry.status());
            ps.setString(5, entry.title());
            JdbcUtil.setNullable(ps, 6, entry.collateral());
            JdbcUtil.setNullable(ps, 7, entry.price());
            JdbcUtil.setNullable(ps, 8, entry.reward());
            JdbcUtil.setNullable(ps, 9, entry.volume());
            ps.setString(10, entry.dateIssued());
            ps.setString(11, entry.dateExpired());
            ps.setString(12, entry.dateCompleted());
            ps.setInt(13, entry.forCorporation() ? 1 : 0);
            JdbcUtil.setNullable(ps, 14, entry.issuerId());
            JdbcUtil.setNullable(ps, 15, entry.assigneeId());
            JdbcUtil.setNullable(ps, 16, entry.acceptorId());
            JdbcUtil.setNullable(ps, 17, entry.startLocationId());
            JdbcUtil.setNullable(ps, 18, entry.endLocationId());
        });
    }

    public List<Long> contractsWithoutItems(long characterId) {
        String sql = """
                SELECT contract_id FROM character_contract
                WHERE character_id = ? AND items_status IS NULL
                ORDER BY date_issued DESC
                """;
        return Queries.list(database, sql, "the contracts without items of character " + characterId,
                ps -> ps.setLong(1, characterId), rs -> rs.getLong(1));
    }

    public void saveItems(long characterId, long contractId, List<ContractItemEntry> items) {
        database.transaction("Failed to save the items of contract " + contractId,
                connection -> saveItems(connection, TABLE, OWNER, characterId, contractId, items));
    }

    static void saveItems(Connection connection, String table, String owner, long ownerId, long contractId,
                          List<ContractItemEntry> items) throws SQLException {
        Queries.save(connection, "DELETE FROM " + table + "_item WHERE " + owner + " = ? AND contract_id = ?", ps -> {
            ps.setLong(1, ownerId);
            ps.setLong(2, contractId);
        });
        Queries.saveAll(connection, """
                INSERT INTO %s_item(
                  %s, contract_id, record_id, type_id, quantity, raw_quantity, is_included)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """.formatted(table, owner), items, (ps, item) -> {
            ps.setLong(1, ownerId);
            ps.setLong(2, contractId);
            ps.setLong(3, item.recordId());
            ps.setInt(4, item.typeId());
            ps.setLong(5, item.quantity());
            JdbcUtil.setNullable(ps, 6, item.rawQuantity());
            ps.setInt(7, item.included() ? 1 : 0);
        });
        setItemsStatus(connection, table, owner, ownerId, contractId, ITEMS_SAVED);
    }

    public void markItemsUnavailable(long characterId, long contractId) {
        database.transaction("Failed to mark the items of contract " + contractId,
                connection -> setItemsStatus(connection, TABLE, OWNER, characterId, contractId, ITEMS_UNAVAILABLE));
    }

    public Optional<List<ContractItemEntry>> findItems(long characterId, long contractId) {
        return findItems(database, "the items of contract " + contractId, TABLE, OWNER, characterId, contractId);
    }

    static Optional<List<ContractItemEntry>> findItems(Database database, String what, String table, String owner,
                                                       long ownerId, long contractId) {
        Queries.Binder contract = ps -> {
            ps.setLong(1, ownerId);
            ps.setLong(2, contractId);
        };
        return database.read(what, ignored -> Queries.first(database,
                        "SELECT items_status FROM " + table + " WHERE " + owner + " = ? AND contract_id = ?",
                        what, contract, rs -> rs.getString(1))
                .filter(ITEMS_SAVED::equals)
                .map(saved -> Queries.list(database, """
                        SELECT record_id, type_id, quantity, raw_quantity, is_included
                        FROM %s_item
                        WHERE %s = ? AND contract_id = ?
                        ORDER BY record_id
                        """.formatted(table, owner), what, contract, rs -> new ContractItemEntry(
                        rs.getLong("record_id"), rs.getInt("type_id"), rs.getLong("quantity"),
                        JdbcUtil.getNullableInt(rs, "raw_quantity"), rs.getInt("is_included") != 0))));
    }

    private static void setItemsStatus(Connection connection, String table, String owner, long ownerId,
                                       long contractId, String status) throws SQLException {
        Queries.save(connection, "UPDATE " + table + " SET items_status = ? WHERE " + owner
                + " = ? AND contract_id = ?", ps -> {
            ps.setString(1, status);
            ps.setLong(2, ownerId);
            ps.setLong(3, contractId);
        });
    }

    public List<ContractRow> listRows() {
        String sql = """
                SELECT ct.character_id, c.character_name, ct.contract_id, ct.type, ct.status, ct.title,
                       ct.collateral, ct.price, ct.reward, ct.volume,
                       ct.date_issued, ct.date_expired, ct.date_completed,
                       ct.issuer_id, ct.assignee_id, ct.acceptor_id, iss.category AS issuer_category,
                       asg.category AS assignee_category, acc.category AS acceptor_category,
                       CASE WHEN ct.issuer_id IS NULL THEN NULL
                            ELSE COALESCE(iss.name, '#' || ct.issuer_id) END AS issuer_name,
                       CASE WHEN ct.assignee_id IS NULL OR ct.assignee_id = 0 THEN NULL
                            ELSE COALESCE(asg.name, '#' || ct.assignee_id) END AS assignee_name,
                       CASE WHEN ct.acceptor_id IS NULL OR ct.acceptor_id = 0 THEN NULL
                            ELSE COALESCE(acc.name, '#' || ct.acceptor_id) END AS acceptor_name,
                       CASE WHEN ct.start_location_id IS NULL THEN NULL
                            ELSE COALESCE(sl.name, 'Location #' || ct.start_location_id) END AS start_location_name,
                       CASE WHEN ct.end_location_id IS NULL THEN NULL
                            ELSE COALESCE(el.name, 'Location #' || ct.end_location_id) END AS end_location_name
                FROM character_contract ct
                JOIN characters c ON c.character_id = ct.character_id
                LEFT JOIN entity_name_cache iss ON iss.entity_id = ct.issuer_id
                LEFT JOIN entity_name_cache asg ON asg.entity_id = ct.assignee_id
                LEFT JOIN entity_name_cache acc ON acc.entity_id = ct.acceptor_id
                LEFT JOIN location_cache sl ON sl.location_id = ct.start_location_id
                LEFT JOIN location_cache el ON el.location_id = ct.end_location_id
                WHERE c.removed_at IS NULL
                ORDER BY ct.date_issued DESC
                """;
        return Queries.list(database, sql, "the contracts", rs -> row(rs, Owner.character(rs)));
    }

    static ContractRow row(ResultSet rs, Owner owner) throws SQLException {
        return new ContractRow(owner.id(), owner.name(), rs.getLong("contract_id"), rs.getString("type"),
                rs.getString("status"), rs.getString("title"), JdbcUtil.getNullableDouble(rs, "collateral"),
                JdbcUtil.getNullableDouble(rs, "price"), JdbcUtil.getNullableDouble(rs, "reward"),
                JdbcUtil.getNullableDouble(rs, "volume"), rs.getString("date_issued"), rs.getString("date_expired"),
                rs.getString("date_completed"), Queries.party(rs, "issuer"), Queries.party(rs, "assignee"),
                Queries.party(rs, "acceptor"), rs.getString("start_location_name"),
                rs.getString("end_location_name"), owner.corporation());
    }
}
