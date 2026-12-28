package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.TrackerSnapshot;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class SnapshotDao {

    private final Database database;

    public SnapshotDao(Database database) {
        this.database = database;
    }

    public void insert(TrackerSnapshot snapshot) {
        String sql = """
                INSERT INTO tracker_snapshot(
                  character_id, captured_at, wallet_balance, assets_value, sell_orders_value, escrow_value,
                  escrow_to_cover_value, manufacturing_value, contract_collateral_value, contracts_value,
                  total_value, implants_value, skill_points, skill_point_value, lp_value)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(character_id, captured_at) DO UPDATE SET
                  wallet_balance = excluded.wallet_balance,
                  assets_value = excluded.assets_value,
                  implants_value = excluded.implants_value,
                  sell_orders_value = excluded.sell_orders_value,
                  escrow_value = excluded.escrow_value,
                  escrow_to_cover_value = excluded.escrow_to_cover_value,
                  manufacturing_value = excluded.manufacturing_value,
                  contract_collateral_value = excluded.contract_collateral_value,
                  contracts_value = excluded.contracts_value,
                  skill_points = excluded.skill_points,
                  skill_point_value = excluded.skill_point_value,
                  lp_value = excluded.lp_value,
                  total_value = excluded.total_value
                """;
        Queries.save(database, sql, "Failed to insert tracker snapshot for " + snapshot.characterId(), ps -> {
            bind(ps, snapshot);
            ps.setDouble(12, snapshot.implantsValue());
            ps.setLong(13, snapshot.skillPoints());
            ps.setDouble(14, snapshot.skillPointValue());
            ps.setDouble(15, snapshot.lpValue());
        });
    }

    static void bind(PreparedStatement ps, TrackerSnapshot snapshot) throws SQLException {
        ps.setLong(1, snapshot.characterId());
        ps.setString(2, snapshot.capturedAt().toString());
        ps.setDouble(3, snapshot.walletBalance());
        ps.setDouble(4, snapshot.assetsValue());
        ps.setDouble(5, snapshot.sellOrdersValue());
        ps.setDouble(6, snapshot.escrowValue());
        ps.setDouble(7, snapshot.escrowToCoverValue());
        ps.setDouble(8, snapshot.manufacturingValue());
        ps.setDouble(9, snapshot.contractCollateralValue());
        ps.setDouble(10, snapshot.contractsValue());
        ps.setDouble(11, snapshot.totalValue());
    }

    public void delete(List<TrackerSnapshot> snapshots) {
        database.transaction("Failed to delete the tracker snapshots", connection -> Queries.saveAll(connection,
                "DELETE FROM tracker_snapshot WHERE character_id = ? AND captured_at = ?", snapshots,
                (ps, snapshot) -> {
                    ps.setLong(1, snapshot.characterId());
                    ps.setString(2, snapshot.capturedAt().toString());
                }));
    }

    public Optional<TrackerSnapshot> findLatest(long characterId) {
        return Queries.first(database,
                "SELECT * FROM tracker_snapshot WHERE character_id = ? ORDER BY captured_at DESC LIMIT 1",
                "the latest tracker snapshot of character " + characterId, ps -> ps.setLong(1, characterId),
                SnapshotDao::snapshot);
    }

    public List<TrackerSnapshot> listBetween(Set<Long> characterIds, Instant from, Instant to) {
        if (characterIds.isEmpty()) {
            return List.of();
        }
        String sql = "SELECT * FROM tracker_snapshot WHERE captured_at BETWEEN ? AND ? "
                + "AND character_id IN (SELECT character_id FROM characters WHERE removed_at IS NULL) "
                + "AND character_id IN (" + JdbcUtil.placeholders(characterIds.size()) + ") ORDER BY captured_at";
        return Queries.list(database, sql, "the tracker snapshots", ps -> {
            ps.setString(1, from.toString());
            ps.setString(2, to.toString());
            JdbcUtil.setAll(ps, 3, characterIds);
        }, SnapshotDao::snapshot);
    }

    private static TrackerSnapshot snapshot(ResultSet rs) throws SQLException {
        return new TrackerSnapshot(
                rs.getLong("character_id"),
                Instant.parse(rs.getString("captured_at")),
                rs.getDouble("wallet_balance"),
                rs.getDouble("assets_value"),
                rs.getDouble("implants_value"),
                rs.getDouble("sell_orders_value"),
                rs.getDouble("escrow_value"),
                rs.getDouble("escrow_to_cover_value"),
                rs.getDouble("manufacturing_value"),
                rs.getDouble("contract_collateral_value"),
                rs.getDouble("contracts_value"),
                rs.getLong("skill_points"),
                rs.getDouble("skill_point_value"),
                rs.getDouble("lp_value"),
                rs.getDouble("total_value"),
                false
        );
    }
}
