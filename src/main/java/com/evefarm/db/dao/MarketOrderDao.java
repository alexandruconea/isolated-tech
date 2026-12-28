package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MarketOrderDao {

    private final Database database;

    public MarketOrderDao(Database database) {
        this.database = database;
    }

    public void saveForCharacter(long characterId, List<MarketOrderEntry> entries) {
        String insertSql = """
                INSERT INTO market_order_current(
                  character_id, order_id, type_id, is_buy_order, price, volume_remain, volume_total,
                  escrow, location_id, issued, duration, state, range, min_volume, fetched_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(character_id, order_id) DO UPDATE SET
                  type_id = excluded.type_id, is_buy_order = excluded.is_buy_order, price = excluded.price,
                  volume_remain = excluded.volume_remain, volume_total = excluded.volume_total,
                  escrow = excluded.escrow, location_id = excluded.location_id, issued = excluded.issued,
                  duration = excluded.duration, state = excluded.state, range = excluded.range,
                  min_volume = excluded.min_volume, fetched_at = excluded.fetched_at
                """;
        String now = Instant.now().toString();
        database.transaction("Failed to save market orders for character " + characterId, connection -> {
            close(connection, "market_order_current", "character_id", characterId);
            Queries.saveAll(connection, insertSql, entries, (ps, entry) -> bind(ps, characterId, entry, now));
        });
    }

    static void close(Connection connection, String table, String owner, long ownerId) throws SQLException {
        Queries.save(connection, "UPDATE " + table + " SET state = ? WHERE " + owner + " = ? AND state = ?", ps -> {
            ps.setString(1, MarketOrderRow.CLOSED);
            ps.setLong(2, ownerId);
            ps.setString(3, MarketOrderRow.ACTIVE);
        });
    }

    static void bind(PreparedStatement ps, long ownerId, MarketOrderEntry entry, String now) throws SQLException {
        ps.setLong(1, ownerId);
        ps.setLong(2, entry.orderId());
        ps.setInt(3, entry.typeId());
        ps.setInt(4, entry.isBuyOrder() ? 1 : 0);
        ps.setDouble(5, entry.price());
        ps.setLong(6, entry.volumeRemain());
        ps.setLong(7, entry.volumeTotal());
        JdbcUtil.setNullable(ps, 8, entry.escrow());
        ps.setLong(9, entry.locationId());
        ps.setString(10, entry.issued());
        JdbcUtil.setNullable(ps, 11, entry.duration());
        ps.setString(12, entry.state());
        ps.setString(13, entry.range());
        JdbcUtil.setNullable(ps, 14, entry.minVolume());
        ps.setString(15, now);
    }

    public Set<Long> openOrderIds(long characterId) {
        String sql = "SELECT order_id FROM market_order_current WHERE character_id = ? AND state = ?";
        return new HashSet<>(Queries.list(database, sql, "the open orders of character " + characterId, ps -> {
            ps.setLong(1, characterId);
            ps.setString(2, MarketOrderRow.ACTIVE);
        }, rs -> rs.getLong("order_id")));
    }

    public Map<Long, String> ownersOfOpenOrders(int typeId) {
        String sql = """
                SELECT o.order_id, c.character_name AS owner FROM market_order_current o
                JOIN characters c ON c.character_id = o.character_id
                WHERE o.type_id = ?1 AND o.state = ?2 AND c.removed_at IS NULL
                UNION ALL
                SELECT o.order_id, co.name FROM corporation_market_order o
                JOIN corporation co ON co.corporation_id = o.corporation_id
                WHERE o.type_id = ?1 AND o.state = ?2
                """;
        return Queries.map(database, sql, "your open orders of type " + typeId, ps -> {
            ps.setInt(1, typeId);
            ps.setString(2, MarketOrderRow.ACTIVE);
        }, rs -> rs.getLong("order_id"), rs -> rs.getString("owner"));
    }

    public List<MarketOrderRow> listRows(boolean includeClosed) {
        StringBuilder sql = new StringBuilder("""
                SELECT o.order_id, o.character_id, c.character_name, o.type_id,
                       COALESCE(t.name, 'Type #' || o.type_id) AS type_name,
                       t.group_name, t.category_name, o.is_buy_order, o.state, o.price, o.volume_remain,
                       o.volume_total, o.escrow, o.location_id,
                       COALESCE(l.name, 'Location #' || o.location_id) AS location_name,
                       o.issued, o.duration, o.range, o.min_volume, t.volume
                FROM market_order_current o
                JOIN characters c ON c.character_id = o.character_id
                LEFT JOIN type_cache t ON t.type_id = o.type_id
                LEFT JOIN location_cache l ON l.location_id = o.location_id
                WHERE c.removed_at IS NULL
                """);
        if (!includeClosed) {
            sql.append(" AND o.state = '").append(MarketOrderRow.ACTIVE).append("'");
        }
        sql.append(" ORDER BY o.issued DESC");

        return Queries.list(database, sql.toString(), "the market orders", rs -> row(rs, Owner.character(rs)));
    }

    static MarketOrderRow row(ResultSet rs, Owner owner) throws SQLException {
        return new MarketOrderRow(rs.getLong("order_id"), owner.id(), owner.name(), rs.getInt("type_id"),
                rs.getString("type_name"), rs.getString("group_name"), rs.getString("category_name"),
                rs.getInt("is_buy_order") != 0, rs.getString("state"), rs.getDouble("price"),
                rs.getLong("volume_remain"), rs.getLong("volume_total"), JdbcUtil.getNullableDouble(rs, "escrow"),
                rs.getLong("location_id"), rs.getString("location_name"), rs.getString("issued"),
                JdbcUtil.getNullableInt(rs, "duration"), rs.getString("range"),
                JdbcUtil.getNullableLong(rs, "min_volume"), rs.getDouble("volume"), null, null, null, null, null,
                null, null, null, null, owner.corporation());
    }

    public Map<Integer, Long> listedForSale(Instant from, Instant to) {
        String sql = """
                SELECT type_id, SUM(volume_total) AS quantity
                FROM market_order_current
                WHERE is_buy_order = 0 AND issued >= ? AND issued < ?
                GROUP BY type_id
                """;
        return Queries.map(database, sql, "the sell orders placed", ps -> {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
        }, rs -> rs.getInt("type_id"), rs -> rs.getLong("quantity"));
    }
}
