package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.PriceDay;

import java.sql.PreparedStatement;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PriceHistoryDao {

    private final Database database;

    public PriceHistoryDao(Database database) {
        this.database = database;
    }

    public Map<Integer, Instant> readAt(long regionId) {
        return Queries.map(database, "SELECT type_id, fetched_at FROM market_daily_price_read WHERE region_id = ?",
                "when the market history was saved", ps -> ps.setLong(1, regionId),
                rs -> rs.getInt(1), rs -> Instant.parse(rs.getString(2)));
    }

    public Map<Integer, LocalDate> lastDays(long regionId) {
        return Queries.map(database,
                "SELECT type_id, MAX(day) FROM market_daily_price WHERE region_id = ? GROUP BY type_id",
                "up to when the market history is saved", ps -> ps.setLong(1, regionId),
                rs -> rs.getInt(1), rs -> LocalDate.ofEpochDay(rs.getLong(2)));
    }

    public Map<Integer, List<PriceDay>> load(long regionId, Collection<Integer> typeIds, LocalDate from) {
        Map<Integer, List<PriceDay>> histories = new HashMap<>();
        if (typeIds.isEmpty()) {
            return histories;
        }
        String sql = """
                SELECT type_id, day, average, highest, lowest, volume, orders
                FROM market_daily_price
                WHERE region_id = ? AND type_id IN (%s) AND day >= ?
                ORDER BY type_id, day
                """.formatted(JdbcUtil.placeholders(typeIds.size()));
        Queries.each(database, sql, "the saved market history", ps -> {
            ps.setLong(1, regionId);
            ps.setLong(JdbcUtil.setAll(ps, 2, typeIds), from.toEpochDay());
        }, rs -> histories.computeIfAbsent(rs.getInt(1), ignored -> new ArrayList<>())
                .add(new PriceDay(LocalDate.ofEpochDay(rs.getLong(2)), rs.getDouble(3), rs.getDouble(4),
                        rs.getDouble(5), rs.getLong(6), rs.getLong(7))));
        return histories;
    }

    public void save(long regionId, Map<Integer, List<PriceDay>> histories, Instant fetchedAt) {
        database.transaction("Failed to save the market history", connection -> {
            try (PreparedStatement day = connection.prepareStatement("""
                    INSERT OR REPLACE INTO market_daily_price(region_id, type_id, day, average, highest, lowest,
                        volume, orders)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """);
                 PreparedStatement read = connection.prepareStatement("""
                    INSERT OR REPLACE INTO market_daily_price_read(region_id, type_id, fetched_at) VALUES (?, ?, ?)
                    """)) {
                for (Map.Entry<Integer, List<PriceDay>> history : histories.entrySet()) {
                    for (PriceDay entry : history.getValue()) {
                        day.setLong(1, regionId);
                        day.setInt(2, history.getKey());
                        day.setLong(3, entry.day().toEpochDay());
                        day.setDouble(4, entry.average());
                        day.setDouble(5, entry.highest());
                        day.setDouble(6, entry.lowest());
                        day.setLong(7, entry.volume());
                        day.setLong(8, entry.orders());
                        day.addBatch();
                    }
                    read.setLong(1, regionId);
                    read.setInt(2, history.getKey());
                    read.setString(3, fetchedAt.toString());
                    read.addBatch();
                }
                day.executeBatch();
                read.executeBatch();
            }
        });
    }
}
