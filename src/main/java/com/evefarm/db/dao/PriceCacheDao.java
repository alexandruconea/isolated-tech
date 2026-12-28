package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.PriceBreakdown;
import com.evefarm.model.PriceMode;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class PriceCacheDao {

    private static final List<String> MARKET_SIDE_COLUMNS = List.of("sell_max", "sell_avg", "sell_median",
            "sell_percentile", "sell_min", "buy_max", "buy_avg", "buy_median", "buy_percentile", "buy_min");

    private record PriceKind(PriceMode mode, boolean sameSideOnly) {
    }

    private static final class Kept {
        private final Map<PriceKind, Map<Integer, Double>> prices = new ConcurrentHashMap<>();
        private volatile Set<Integer> averagePriced;
    }

    private final Database database;
    private volatile Kept kept = new Kept();

    public PriceCacheDao(Database database) {
        this.database = database;
    }

    public OptionalDouble findUnitPrice(int typeId, PriceMode mode) {
        return findPrice(typeId, mode, false);
    }

    public OptionalDouble findMarketSidePrice(int typeId, PriceMode mode) {
        return findPrice(typeId, mode, true);
    }

    private OptionalDouble findPrice(int typeId, PriceMode mode, boolean sameSideOnly) {
        String sql = """
                SELECT average_price, adjusted_price, sell_max, sell_avg, sell_median,
                       sell_percentile, sell_min, buy_max, buy_avg, buy_median, buy_percentile, buy_min
                FROM price_cache WHERE type_id = ?
                """;
        return Queries.first(database, sql, "the price of type " + typeId, ps -> ps.setInt(1, typeId),
                        rs -> resolveUnitPrice(rs, mode, sameSideOnly))
                .map(OptionalDouble::of).orElseGet(OptionalDouble::empty);
    }

    public Map<Integer, Double> findAllUnitPrices(PriceMode mode) {
        return findAllPrices(mode, false);
    }

    public Map<Integer, Double> findAllMarketSidePrices(PriceMode mode) {
        return findAllPrices(mode, true);
    }

    private Map<Integer, Double> findAllPrices(PriceMode mode, boolean sameSideOnly) {
        Kept current = kept;
        PriceKind kind = new PriceKind(mode, sameSideOnly);
        Map<Integer, Double> prices = current.prices.get(kind);
        if (prices == null) {
            prices = Collections.unmodifiableMap(readAllPrices(mode, sameSideOnly));
            current.prices.put(kind, prices);
        }
        return prices;
    }

    private void replace(String failure, Database.Work work) {
        database.transaction(failure, work);
        kept = new Kept();
    }

    private Map<Integer, Double> readAllPrices(PriceMode mode, boolean sameSideOnly) {
        String sql = """
                SELECT type_id, average_price, adjusted_price, sell_max, sell_avg, sell_median,
                       sell_percentile, sell_min, buy_max, buy_avg, buy_median, buy_percentile, buy_min
                FROM price_cache
                """;
        Map<Integer, Double> result = new HashMap<>();
        Queries.each(database, sql, "the prices", rs -> {
            Double value = resolveUnitPrice(rs, mode, sameSideOnly);
            if (value != null) {
                result.put(rs.getInt("type_id"), value);
            }
        });
        return result;
    }

    private Double resolveUnitPrice(ResultSet rs, PriceMode mode, boolean sameSideOnly) throws SQLException {
        Double specific = switch (mode) {
            case SELL_MAX -> JdbcUtil.getNullableDouble(rs, "sell_max");
            case SELL_AVG -> JdbcUtil.getNullableDouble(rs, "sell_avg");
            case SELL_MEDIAN -> JdbcUtil.getNullableDouble(rs, "sell_median");
            case SELL_PERCENTILE -> JdbcUtil.getNullableDouble(rs, "sell_percentile");
            case SELL_MIN -> JdbcUtil.getNullableDouble(rs, "sell_min");
            case BUY_MAX -> JdbcUtil.getNullableDouble(rs, "buy_max");
            case BUY_AVG -> JdbcUtil.getNullableDouble(rs, "buy_avg");
            case BUY_MEDIAN -> JdbcUtil.getNullableDouble(rs, "buy_median");
            case BUY_PERCENTILE -> JdbcUtil.getNullableDouble(rs, "buy_percentile");
            case BUY_MIN -> JdbcUtil.getNullableDouble(rs, "buy_min");
            case MIDPOINT -> midpoint(JdbcUtil.getNullableDouble(rs, "sell_min"),
                    JdbcUtil.getNullableDouble(rs, "buy_max"));
        };
        if (specific != null && specific > 0) {
            return specific;
        }
        if (sameSideOnly && hasMarketSides(rs)) {
            return null;
        }
        double average = rs.getDouble("average_price");
        if (!rs.wasNull() && average > 0) {
            return average;
        }
        double adjusted = rs.getDouble("adjusted_price");
        return !rs.wasNull() && adjusted > 0 ? adjusted : null;
    }

    private static boolean hasMarketSides(ResultSet rs) throws SQLException {
        for (String column : MARKET_SIDE_COLUMNS) {
            if (JdbcUtil.getNullableDouble(rs, column) != null) {
                return true;
            }
        }
        return false;
    }

    private Double midpoint(Double sellMin, Double buyMax) {
        boolean hasSell = sellMin != null && sellMin > 0;
        boolean hasBuy = buyMax != null && buyMax > 0;
        if (hasSell && hasBuy) {
            return (sellMin + buyMax) / 2;
        }
        if (hasSell) {
            return sellMin;
        }
        if (hasBuy) {
            return buyMax;
        }
        return null;
    }

    public record AverageAdjusted(Double average, Double adjusted) {
    }

    public void replaceAll(Map<Integer, AverageAdjusted> typeIdToAverageAdjusted) {
        String sql = """
                INSERT INTO price_cache(type_id, average_price, adjusted_price, updated_at)
                VALUES (?, ?, ?, ?)
                ON CONFLICT(type_id) DO UPDATE SET
                  average_price = excluded.average_price,
                  adjusted_price = excluded.adjusted_price,
                  sell_max = NULL, sell_avg = NULL, sell_median = NULL, sell_percentile = NULL, sell_min = NULL,
                  buy_max = NULL, buy_avg = NULL, buy_median = NULL, buy_percentile = NULL, buy_min = NULL,
                  sell_volume = NULL, buy_volume = NULL,
                  updated_at = excluded.updated_at
                """;
        String now = Instant.now().toString();
        replace("Failed to replace price_cache", connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                for (Map.Entry<Integer, AverageAdjusted> entry : typeIdToAverageAdjusted.entrySet()) {
                    ps.setInt(1, entry.getKey());
                    JdbcUtil.setNullable(ps, 2, entry.getValue().average());
                    JdbcUtil.setNullable(ps, 3, entry.getValue().adjusted());
                    ps.setString(4, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    public void replaceAllDetailed(Map<Integer, PriceBreakdown> breakdown) {
        String sql = """
                INSERT INTO price_cache(
                  type_id, average_price, adjusted_price,
                  sell_max, sell_avg, sell_median, sell_percentile, sell_min,
                  buy_max, buy_avg, buy_median, buy_percentile, buy_min,
                  sell_volume, buy_volume, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(type_id) DO UPDATE SET
                  average_price = excluded.average_price,
                  adjusted_price = excluded.adjusted_price,
                  sell_max = excluded.sell_max,
                  sell_avg = excluded.sell_avg,
                  sell_median = excluded.sell_median,
                  sell_percentile = excluded.sell_percentile,
                  sell_min = excluded.sell_min,
                  buy_max = excluded.buy_max,
                  buy_avg = excluded.buy_avg,
                  buy_median = excluded.buy_median,
                  buy_percentile = excluded.buy_percentile,
                  buy_min = excluded.buy_min,
                  sell_volume = excluded.sell_volume,
                  buy_volume = excluded.buy_volume,
                  updated_at = excluded.updated_at
                """;
        String now = Instant.now().toString();
        replace("Failed to replace price_cache (detailed)", connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                for (Map.Entry<Integer, PriceBreakdown> entry : breakdown.entrySet()) {
                    PriceBreakdown b = entry.getValue();
                    Double bestSell = firstPositive(b.sellAvg(), b.sellMin(), b.sellMax(), b.sellMedian(), b.sellPercentile());
                    Double bestBuy = firstPositive(b.buyAvg(), b.buyMax(), b.buyMin(), b.buyMedian(), b.buyPercentile());
                    ps.setInt(1, entry.getKey());
                    JdbcUtil.setNullable(ps, 2, bestSell);
                    JdbcUtil.setNullable(ps, 3, bestBuy);
                    JdbcUtil.setNullable(ps, 4, b.sellMax());
                    JdbcUtil.setNullable(ps, 5, b.sellAvg());
                    JdbcUtil.setNullable(ps, 6, b.sellMedian());
                    JdbcUtil.setNullable(ps, 7, b.sellPercentile());
                    JdbcUtil.setNullable(ps, 8, b.sellMin());
                    JdbcUtil.setNullable(ps, 9, b.buyMax());
                    JdbcUtil.setNullable(ps, 10, b.buyAvg());
                    JdbcUtil.setNullable(ps, 11, b.buyMedian());
                    JdbcUtil.setNullable(ps, 12, b.buyPercentile());
                    JdbcUtil.setNullable(ps, 13, b.buyMin());
                    JdbcUtil.setNullable(ps, 14, b.sellVolume());
                    JdbcUtil.setNullable(ps, 15, b.buyVolume());
                    ps.setString(16, now);
                    ps.addBatch();
                }
                ps.executeBatch();
            }
        });
    }

    private static Double firstPositive(Double... values) {
        for (Double value : values) {
            if (value != null && value > 0) {
                return value;
            }
        }
        return null;
    }

    public Map<Integer, Double> findAllSellVolumes() {
        return Queries.map(database, "SELECT type_id, sell_volume FROM price_cache WHERE sell_volume IS NOT NULL",
                "the sell volumes", rs -> rs.getInt("type_id"), rs -> rs.getDouble("sell_volume"));
    }

    public Set<Integer> findAveragePricedTypeIds() {
        Kept current = kept;
        Set<Integer> averagePriced = current.averagePriced;
        if (averagePriced == null) {
            averagePriced = Collections.unmodifiableSet(readAveragePricedTypeIds());
            current.averagePriced = averagePriced;
        }
        return averagePriced;
    }

    private Set<Integer> readAveragePricedTypeIds() {
        String sql = "SELECT type_id FROM price_cache WHERE COALESCE(" + String.join(", ", MARKET_SIDE_COLUMNS)
                + ") IS NULL AND (average_price > 0 OR adjusted_price > 0)";
        return new HashSet<>(Queries.list(database, sql, "the average prices", rs -> rs.getInt("type_id")));
    }

    public Set<Integer> findStaleTypeIds(Collection<Integer> typeIds, Instant freshSince) {
        Set<Integer> stale = new HashSet<>(typeIds);
        Queries.eachOf(database, "SELECT type_id, updated_at FROM price_cache WHERE type_id IN (%s)",
                "the age of the prices", typeIds, rs -> {
                    if (isFresh(rs.getString("updated_at"), freshSince)) {
                        stale.remove(rs.getInt("type_id"));
                    }
                });
        return stale;
    }

    private static boolean isFresh(String updatedAt, Instant freshSince) {
        try {
            return updatedAt != null && !Instant.parse(updatedAt).isBefore(freshSince);
        } catch (DateTimeParseException e) {
            return false;
        }
    }
}
