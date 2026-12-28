package com.evefarm.pictures.account;

import com.evefarm.pictures.MarketPrices;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

final class Book implements AutoCloseable {

    interface Reader<T> {
        T read(ResultSet row) throws SQLException;
    }

    private static final long SEED = 20_261_228;
    private static final int SECONDS_OF_DAY = 86_400;

    private final Instant now = Instant.now().truncatedTo(ChronoUnit.SECONDS);
    private final Random chance = new Random(SEED);
    private final Map<String, PreparedStatement> statements = new HashMap<>();
    private final Map<String, Integer> types = new HashMap<>();
    private final Set<String> unknown = new TreeSet<>();
    private final Connection connection;
    private final MarketPrices prices;

    Book(Path file, MarketPrices prices) throws SQLException {
        this.prices = prices;
        connection = DriverManager.getConnection("jdbc:sqlite:" + file);
        connection.setAutoCommit(false);
    }

    void add(String into, Object... values) {
        change("INSERT OR REPLACE INTO " + into + " VALUES ("
                + String.join(", ", Collections.nCopies(values.length, "?")) + ")", values);
    }

    void change(String sql, Object... values) {
        try {
            filled(sql, values).executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(sql + " with " + Arrays.toString(values), e);
        }
    }

    <T> List<T> read(String sql, Reader<T> reader, Object... values) {
        try (ResultSet rows = filled(sql, values).executeQuery()) {
            List<T> read = new ArrayList<>();
            while (rows.next()) {
                read.add(reader.read(rows));
            }
            return read;
        } catch (SQLException e) {
            throw new IllegalStateException(sql + " with " + Arrays.toString(values), e);
        }
    }

    Number number(String sql, Object... values) {
        List<Double> found = read(sql, row -> row.getDouble(1), values);
        if (found.isEmpty()) {
            unknown.add(values.length == 0 ? sql : Arrays.toString(values));
            return 0;
        }
        return found.getFirst();
    }

    private PreparedStatement filled(String sql, Object... values) throws SQLException {
        PreparedStatement statement = statements.get(sql);
        if (statement == null) {
            statement = connection.prepareStatement(sql);
            statements.put(sql, statement);
        }
        for (int i = 0; i < values.length; i++) {
            statement.setObject(i + 1, switch (values[i]) {
                case null -> null;
                case Instant time -> time.toString();
                case LocalDate day -> day.toString();
                case Boolean yes -> yes ? 1 : 0;
                case Pilot pilot -> pilot.id();
                case Place place -> place.id(this);
                default -> values[i];
            });
        }
        return statement;
    }

    void know(String item, int type) {
        types.putIfAbsent(item, type);
    }

    int type(String item) {
        if (!types.containsKey(item)) {
            unknown.add(item);
        }
        return types.getOrDefault(item, 0);
    }

    long system(String name) {
        return number("SELECT system_id FROM sde_map_system WHERE name = ?", name).longValue();
    }

    long blueprintOf(String product) {
        return number("""
                SELECT blueprint_id FROM sde_industry_product WHERE product_id = ? AND activity_id IN (1, 9, 11)
                ORDER BY blueprint_id LIMIT 1""", type(product)).longValue();
    }

    double price(String item) {
        return prices.of(type(item));
    }

    MarketPrices prices() {
        return prices;
    }

    Instant now() {
        return now;
    }

    Instant ago(double days) {
        return now.minusSeconds((long) (days * SECONDS_OF_DAY));
    }

    Instant at(int daysAgo, double hour) {
        return now.truncatedTo(ChronoUnit.DAYS).minus(daysAgo, ChronoUnit.DAYS).plusSeconds((long) (hour * 3600));
    }

    LocalDate day(int daysAgo) {
        return LocalDate.ofInstant(now, ZoneOffset.UTC).minusDays(daysAgo);
    }

    Random chance() {
        return chance;
    }

    boolean happens(double share) {
        return chance.nextDouble() < share;
    }

    double between(double least, double most) {
        return least + chance.nextDouble() * (most - least);
    }

    @SafeVarargs
    final <T> T any(T... choices) {
        return choices[chance.nextInt(choices.length)];
    }

    static double cents(double isk) {
        return Math.round(isk * 100) / 100.0;
    }

    void checkWhatIsMissing() {
        if (!unknown.isEmpty()) {
            throw new IllegalStateException("EVE doesn't know: " + unknown);
        }
        List<String> orphans = read("PRAGMA foreign_key_check", row -> row.getString(1) + " of " + row.getString(3));
        if (!orphans.isEmpty()) {
            throw new IllegalStateException("Rows without what they belong to: " + new TreeSet<>(orphans));
        }
    }

    @Override
    public void close() throws SQLException {
        for (PreparedStatement statement : statements.values()) {
            statement.close();
        }
        connection.commit();
        connection.close();
    }
}
