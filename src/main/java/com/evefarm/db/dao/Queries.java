package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.AssetRow;
import com.evefarm.model.Corporation;
import com.evefarm.model.Party;
import com.evefarm.util.Chunks;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

final class Queries {

    @FunctionalInterface
    interface Binder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    @FunctionalInterface
    interface RowBinder<T> {
        void bind(PreparedStatement ps, T row) throws SQLException;
    }

    @FunctionalInterface
    interface RowReader<T> {
        T read(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    interface RowUse {
        void use(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    interface LaterBinder {
        void bind(PreparedStatement ps, int index) throws SQLException;
    }

    private static final int MOST_VALUES = 500;
    private static final Binder NO_VALUES = ps -> {
    };;

    static final String PLACE_COLUMNS = """
             a.location_id,
             COALESCE(l.name, s.name, CASE WHEN a.location_id IS NULL THEN 'Unknown'
                                           ELSE 'Location #' || a.location_id END) AS location_name,
             COALESCE(l.type_id, s.type_id) AS location_type_id
            """;
    static final String PLACE_TABLES = """
            LEFT JOIN location_cache l ON l.location_id = a.location_id
            LEFT JOIN sde_map_station s ON s.station_id = a.location_id
            """;

    private Queries() {
    }

    static void each(Database database, String sql, String what, Binder binder, RowUse use) {
        database.read(what, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                binder.bind(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        use.use(rs);
                    }
                }
            }
            return null;
        });
    }

    static void each(Database database, String sql, String what, RowUse use) {
        each(database, sql, what, NO_VALUES, use);
    }

    static <T> List<T> list(Database database, String sql, String what, RowReader<T> reader) {
        return list(database, sql, what, NO_VALUES, reader);
    }

    static <T> List<T> list(Database database, String sql, String what, Binder binder, RowReader<T> reader) {
        List<T> rows = new ArrayList<>();
        each(database, sql, what, binder, rs -> rows.add(reader.read(rs)));
        return rows;
    }

    static <T> Optional<T> first(Database database, String sql, String what, Binder binder, RowReader<T> reader) {
        return database.read(what, connection -> {
            try (PreparedStatement ps = connection.prepareStatement(sql)) {
                binder.bind(ps);
                try (ResultSet rs = ps.executeQuery()) {
                    return rs.next() ? Optional.ofNullable(reader.read(rs)) : Optional.empty();
                }
            }
        });
    }

    static <T> void eachOf(Database database, String sql, String what, Collection<T> values, RowUse use) {
        eachOf(database, sql, what, values, (ps, index) -> {
        }, use);
    }

    static <T> void eachOf(Database database, String sql, String what, Collection<T> values, LaterBinder others,
                           RowUse use) {
        database.read(what, ignored -> {
            for (List<T> some : Chunks.of(values.stream().distinct().toList(), MOST_VALUES)) {
                each(database, sql.formatted(JdbcUtil.placeholders(some.size())), what,
                        ps -> others.bind(ps, JdbcUtil.setAll(ps, 1, some)), use);
            }
            return null;
        });
    }

    static <K, V> Map<K, V> map(Database database, String sql, String what, RowReader<K> key, RowReader<V> value) {
        return map(database, sql, what, NO_VALUES, key, value);
    }

    static <K, V> Map<K, V> map(Database database, String sql, String what, Binder binder, RowReader<K> key,
                                RowReader<V> value) {
        Map<K, V> rows = new HashMap<>();
        each(database, sql, what, binder, rs -> rows.put(key.read(rs), value.read(rs)));
        return rows;
    }

    static int count(Database database, String sql, String what) {
        return first(database, sql, what, NO_VALUES, rs -> rs.getInt(1)).orElse(0);
    }

    static boolean any(Database database, String sql, String what) {
        return first(database, sql, what, NO_VALUES, rs -> true).isPresent();
    }

    static int save(Database database, String sql, String failure, Binder binder) {
        return database.transactionResult(failure, connection -> save(connection, sql, binder));
    }

    static int save(Connection connection, String sql, Binder binder) throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        }
    }

    static <T> void saveAll(Connection connection, String sql, Iterable<T> rows, RowBinder<T> binder)
            throws SQLException {
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            for (T row : rows) {
                binder.bind(ps, row);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    static double sum(Database database, String sql, long corporationId) {
        return first(database, sql, "the totals of corporation " + corporationId,
                ps -> ps.setLong(1, corporationId), rs -> rs.getDouble(1)).orElse(0.0);
    }

    static Party party(ResultSet rs, String who) throws SQLException {
        return new Party(JdbcUtil.getNullableLong(rs, who + "_id"), rs.getString(who + "_name"),
                rs.getString(who + "_category"));
    }

    static AssetRow.Place place(ResultSet rs, Map<Long, AssetRow.Place> read) throws SQLException {
        Long id = JdbcUtil.getNullableLong(rs, "location_id");
        AssetRow.Place place = read.get(id);
        if (place == null) {
            place = new AssetRow.Place(id, rs.getString("location_name"),
                    JdbcUtil.getNullableLong(rs, "location_type_id"));
            read.put(id, place);
        }
        return place;
    }

    static String label(String name, String ticker) {
        return new Corporation(0, name, ticker).label();
    }
}
