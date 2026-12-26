package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.MarketQuote;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public final class MarketQuoteDao {

    private final Database database;

    public MarketQuoteDao(Database database) {
        this.database = database;
    }

    public Map<Integer, MarketQuote> load(long placeId) {
        synchronized (database) {
            try (PreparedStatement ps = database.connection().prepareStatement(
                    "SELECT * FROM market_place_price WHERE place_id = ?")) {
                ps.setLong(1, placeId);
                Map<Integer, MarketQuote> quotes = new HashMap<>();
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        int typeId = rs.getInt("type_id");
                        quotes.put(typeId, new MarketQuote(typeId,
                                JdbcUtil.getNullableDouble(rs, "sell_min"),
                                JdbcUtil.getNullableDouble(rs, "sell_percentile"),
                                JdbcUtil.getNullableDouble(rs, "sell_median"),
                                JdbcUtil.getNullableDouble(rs, "sell_avg"),
                                JdbcUtil.getNullableDouble(rs, "buy_max"),
                                JdbcUtil.getNullableDouble(rs, "buy_percentile"),
                                JdbcUtil.getNullableDouble(rs, "buy_median"),
                                JdbcUtil.getNullableDouble(rs, "buy_avg"),
                                rs.getDouble("sell_volume"), rs.getDouble("buy_volume"),
                                rs.getInt("sell_orders"), rs.getInt("buy_orders"),
                                Instant.parse(rs.getString("fetched_at"))));
                    }
                }
                return quotes;
            } catch (SQLException e) {
                throw new IllegalStateException("Failed to read the saved market prices", e);
            }
        }
    }

    public void save(long placeId, Collection<MarketQuote> quotes) {
        database.transaction("Failed to save the market prices", connection -> {
            try (PreparedStatement ps = connection.prepareStatement("""
                    INSERT OR REPLACE INTO market_place_price(place_id, type_id, sell_min, sell_percentile,
                        sell_median, sell_avg, buy_max, buy_percentile, buy_median, buy_avg, sell_volume, buy_volume,
                        sell_orders, buy_orders, fetched_at)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """)) {
                for (MarketQuote quote : quotes) {
                    ps.setLong(1, placeId);
                    ps.setInt(2, quote.typeId());
                    JdbcUtil.setNullable(ps, 3, quote.sellMin());
                    JdbcUtil.setNullable(ps, 4, quote.sellPercentile());
                    JdbcUtil.setNullable(ps, 5, quote.sellMedian());
                    JdbcUtil.setNullable(ps, 6, quote.sellAverage());
                    JdbcUtil.setNullable(ps, 7, quote.buyMax());
                    JdbcUtil.setNullable(ps, 8, quote.buyPercentile());
                    JdbcUtil.setNullable(ps, 9, quote.buyMedian());
                    JdbcUtil.setNullable(ps, 10, quote.buyAverage());
                    ps.setDouble(11, quote.sellVolume());
                    ps.setDouble(12, quote.buyVolume());
                    ps.setInt(13, quote.sellOrders());
                    ps.setInt(14, quote.buyOrders());
                    ps.setString(15, quote.fetchedAt().toString());
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }
}
