package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.AbyssFleet;
import com.evefarm.model.AbyssTier;
import com.evefarm.model.AbyssWeather;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalLoot;
import com.evefarm.model.AbyssalRun;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class AbyssalRunDao {

    private static final String RUNS = """
            SELECT r.*, c.character_name
            FROM abyssal_run r
            JOIN characters c ON c.character_id = r.character_id
            WHERE c.removed_at IS NULL
            """;

    private final Database database;

    public AbyssalRunDao(Database database) {
        this.database = database;
    }

    public long save(AbyssalRun run, List<AbyssalLoot> loot) {
        return save(run, loot, null);
    }

    public long save(AbyssalRun run, List<AbyssalLoot> loot, AbyssalCargo cargo) {
        return database.transactionResult("Failed to save the Abyssal run", connection -> {
            long id = run.id() > 0 ? update(connection, run) : insert(connection, run);
            try (PreparedStatement delete = connection.prepareStatement(
                    "DELETE FROM abyssal_run_loot WHERE run_id = ?")) {
                delete.setLong(1, id);
                delete.executeUpdate();
            }
            try (PreparedStatement insert = connection.prepareStatement(
                    "INSERT INTO abyssal_run_loot(run_id, type_id, type_name, quantity, unit_price) "
                            + "VALUES (?, ?, ?, ?, ?)")) {
                for (AbyssalLoot item : loot) {
                    insert.setLong(1, id);
                    insert.setInt(2, item.typeId());
                    insert.setString(3, item.typeName());
                    insert.setLong(4, item.quantity());
                    JdbcUtil.setNullable(insert, 5, item.unitPrice());
                    insert.addBatch();
                }
                insert.executeBatch();
            }
            if (cargo != null) {
                try (PreparedStatement upsert = connection.prepareStatement(
                        "INSERT OR REPLACE INTO abyssal_run_cargo(run_id, cargo_before, cargo_after) "
                                + "VALUES (?, ?, ?)")) {
                    upsert.setLong(1, id);
                    upsert.setString(2, cargo.before());
                    upsert.setString(3, cargo.after());
                    upsert.executeUpdate();
                }
            }
            return id;
        });
    }

    private static long insert(Connection connection, AbyssalRun run) throws SQLException {
        String sql = """
                INSERT INTO abyssal_run(character_id, started_at, duration_seconds, tier, weather, fleet,
                  ship_type_id, ship_name, survived, loot_value, filament_cost, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, run);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                keys.next();
                return keys.getLong(1);
            }
        }
    }

    private static long update(Connection connection, AbyssalRun run) throws SQLException {
        String sql = """
                UPDATE abyssal_run SET character_id = ?, started_at = ?, duration_seconds = ?, tier = ?, weather = ?,
                  fleet = ?, ship_type_id = ?, ship_name = ?, survived = ?, loot_value = ?, filament_cost = ?,
                  notes = ?
                WHERE id = ?
                """;
        try (PreparedStatement ps = connection.prepareStatement(sql)) {
            bind(ps, run);
            ps.setLong(13, run.id());
            ps.executeUpdate();
            return run.id();
        }
    }

    private static void bind(PreparedStatement ps, AbyssalRun run) throws SQLException {
        ps.setLong(1, run.characterId());
        ps.setString(2, run.startedAt().toString());
        JdbcUtil.setNullable(ps, 3, run.durationSeconds());
        JdbcUtil.setNullable(ps, 4, run.tier() == null ? null : run.tier().level());
        ps.setString(5, run.weather() == null ? null : run.weather().name());
        ps.setString(6, run.fleet() == null ? null : run.fleet().name());
        JdbcUtil.setNullable(ps, 7, run.shipTypeId());
        ps.setString(8, run.shipName());
        ps.setInt(9, run.survived() ? 1 : 0);
        ps.setDouble(10, run.lootValue());
        JdbcUtil.setNullable(ps, 11, run.filamentCost());
        ps.setString(12, run.notes());
    }

    public void delete(long runId) {
        Queries.save(database, "DELETE FROM abyssal_run WHERE id = ?", "Failed to delete Abyssal run " + runId,
                ps -> ps.setLong(1, runId));
    }

    public List<String> listShipNames() {
        String sql = """
                SELECT MIN(name) FROM (
                    SELECT ship_name AS name, 1 AS flown FROM abyssal_run WHERE ship_name IS NOT NULL
                    UNION ALL
                    SELECT name, 0 FROM type_cache WHERE category_name = 'Ship'
                    UNION ALL
                    SELECT name, 0 FROM sde_industry_type WHERE category_name = 'Ship' AND published = 1)
                GROUP BY name COLLATE NOCASE
                ORDER BY SUM(flown) DESC, LENGTH(name), name COLLATE NOCASE
                """;
        return Queries.list(database, sql, "the names of the ships", rs -> rs.getString(1));
    }

    public List<AbyssalRun> listRuns() {
        return Queries.list(database, RUNS + "ORDER BY r.started_at DESC, r.id DESC", "the Abyssal runs",
                AbyssalRunDao::run);
    }

    public Optional<AbyssalRun> find(long runId) {
        return Queries.first(database, RUNS + "AND r.id = ?", "Abyssal run " + runId, ps -> ps.setLong(1, runId),
                AbyssalRunDao::run);
    }

    public Optional<Long> findLatestId(long characterId) {
        return Queries.first(database,
                "SELECT id FROM abyssal_run WHERE character_id = ? ORDER BY started_at DESC, id DESC LIMIT 1",
                "the latest Abyssal run of character " + characterId, ps -> ps.setLong(1, characterId),
                rs -> rs.getLong("id"));
    }

    private static AbyssalRun run(ResultSet rs) throws SQLException {
        Integer tier = JdbcUtil.getNullableInt(rs, "tier");
        String weather = rs.getString("weather");
        String fleet = rs.getString("fleet");
        return new AbyssalRun(
                rs.getLong("id"),
                rs.getLong("character_id"),
                rs.getString("character_name"),
                Instant.parse(rs.getString("started_at")),
                JdbcUtil.getNullableInt(rs, "duration_seconds"),
                tier == null ? null : tierOf(tier),
                weather == null ? null : AbyssWeather.valueOf(weather),
                fleet == null ? null : AbyssFleet.valueOf(fleet),
                JdbcUtil.getNullableInt(rs, "ship_type_id"),
                rs.getString("ship_name"),
                rs.getInt("survived") != 0,
                rs.getDouble("loot_value"),
                JdbcUtil.getNullableDouble(rs, "filament_cost"),
                rs.getString("notes"));
    }

    public List<AbyssalLoot> listLoot(long runId) {
        String sql = "SELECT type_id, type_name, quantity, unit_price FROM abyssal_run_loot WHERE run_id = ? "
                + "ORDER BY quantity * COALESCE(unit_price, 0) DESC, type_name";
        return Queries.list(database, sql, "the loot of Abyssal run " + runId, ps -> ps.setLong(1, runId),
                rs -> new AbyssalLoot(rs.getInt("type_id"), rs.getString("type_name"), rs.getLong("quantity"),
                        JdbcUtil.getNullableDouble(rs, "unit_price")));
    }

    public Optional<AbyssalCargo> findCargo(long runId) {
        return Queries.first(database, "SELECT cargo_before, cargo_after FROM abyssal_run_cargo WHERE run_id = ?",
                "the cargo of Abyssal run " + runId, ps -> ps.setLong(1, runId),
                rs -> new AbyssalCargo(rs.getString("cargo_before"), rs.getString("cargo_after")));
    }

    public Map<Integer, String> listIgnoredItems() {
        Map<Integer, String> items = new LinkedHashMap<>();
        Queries.each(database, "SELECT type_id, type_name FROM abyssal_ignored_item ORDER BY type_name COLLATE NOCASE",
                "the items ignored as Abyssal loot", rs -> items.put(rs.getInt("type_id"), rs.getString("type_name")));
        return items;
    }

    public void ignoreItems(Map<Integer, String> namesByType) {
        database.transaction("Failed to ignore items as Abyssal loot", connection -> Queries.saveAll(connection,
                "INSERT OR REPLACE INTO abyssal_ignored_item(type_id, type_name) VALUES (?, ?)",
                namesByType.entrySet(), (ps, item) -> {
                    ps.setInt(1, item.getKey());
                    ps.setString(2, item.getValue());
                }));
    }

    public void unignoreItems(Collection<Integer> typeIds) {
        database.transaction("Failed to stop ignoring items", connection -> Queries.saveAll(connection,
                "DELETE FROM abyssal_ignored_item WHERE type_id = ?", typeIds,
                (ps, typeId) -> ps.setInt(1, typeId)));
    }

    private static AbyssTier tierOf(int level) {
        for (AbyssTier tier : AbyssTier.values()) {
            if (tier.level() == level) {
                return tier;
            }
        }
        return null;
    }
}
