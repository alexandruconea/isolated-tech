package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.JdbcUtil;
import com.evefarm.model.ContractEntry;
import com.evefarm.model.ContractItemEntry;
import com.evefarm.model.ContractRow;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;

import java.time.Clock;
import java.util.List;
import java.util.Optional;

public final class CorporationMarketDao {

    private static final String CONTRACTS = "corporation_contract";
    private static final String OWNER = "corporation_id";

    public record Order(MarketOrderEntry entry, Integer walletDivision) {
    }

    private final Database database;
    private final Clock clock;

    public CorporationMarketDao(Database database, Clock clock) {
        this.database = database;
        this.clock = clock;
    }

    public void saveOrders(long corporationId, List<Order> orders) {
        String insertSql = """
                INSERT INTO corporation_market_order(
                  corporation_id, order_id, type_id, is_buy_order, price, volume_remain, volume_total,
                  escrow, location_id, issued, duration, state, range, min_volume, fetched_at, wallet_division)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT(corporation_id, order_id) DO UPDATE SET
                  type_id = excluded.type_id, is_buy_order = excluded.is_buy_order, price = excluded.price,
                  volume_remain = excluded.volume_remain, volume_total = excluded.volume_total,
                  escrow = excluded.escrow, location_id = excluded.location_id, issued = excluded.issued,
                  duration = excluded.duration, state = excluded.state, range = excluded.range,
                  min_volume = excluded.min_volume, fetched_at = excluded.fetched_at,
                  wallet_division = excluded.wallet_division
                """;
        String now = clock.instant().toString();
        database.transaction("Failed to save the market orders of corporation " + corporationId, connection -> {
            MarketOrderDao.close(connection, "corporation_market_order", OWNER, corporationId);
            Queries.saveAll(connection, insertSql, orders, (ps, order) -> {
                MarketOrderDao.bind(ps, corporationId, order.entry(), now);
                JdbcUtil.setNullable(ps, 16, order.walletDivision());
            });
        });
    }

    public List<MarketOrderRow> listOrderRows(boolean includeClosed) {
        String sql = """
                SELECT o.order_id, o.corporation_id, co.name AS corporation_name, co.ticker,
                       o.wallet_division, d.name AS division_name, o.type_id,
                       COALESCE(t.name, 'Type #' || o.type_id) AS type_name, t.group_name, t.category_name,
                       o.is_buy_order, o.state, o.price, o.volume_remain, o.volume_total, o.escrow, o.location_id,
                       COALESCE(l.name, 'Location #' || o.location_id) AS location_name,
                       o.issued, o.duration, o.range, o.min_volume, t.volume
                FROM corporation_market_order o
                JOIN corporation co ON co.corporation_id = o.corporation_id
                LEFT JOIN corporation_division d ON d.corporation_id = o.corporation_id AND d.kind = 'wallet'
                     AND d.division = o.wallet_division
                LEFT JOIN type_cache t ON t.type_id = o.type_id
                LEFT JOIN location_cache l ON l.location_id = o.location_id
                WHERE ? = 1 OR o.state = ?
                ORDER BY o.issued DESC
                """;
        return Queries.list(database, sql, "the corporation market orders", ps -> {
            ps.setInt(1, includeClosed ? 1 : 0);
            ps.setString(2, MarketOrderRow.ACTIVE);
        }, rs -> {
            Integer division = JdbcUtil.getNullableInt(rs, "wallet_division");
            return MarketOrderDao.row(rs, Owner.corporation(rs).and(division == null ? null
                    : CorporationDao.walletName(division, rs.getString("division_name"))));
        });
    }

    public double sellOrdersValue(long corporationId) {
        return Queries.sum(database, """
                SELECT COALESCE(SUM(price * volume_remain), 0) FROM corporation_market_order
                WHERE corporation_id = ? AND is_buy_order = 0 AND state = 'active'
                """, corporationId);
    }

    public double escrowValue(long corporationId) {
        return Queries.sum(database, """
                SELECT COALESCE(SUM(COALESCE(escrow, 0)), 0) FROM corporation_market_order
                WHERE corporation_id = ? AND is_buy_order = 1 AND state = 'active'
                """, corporationId);
    }

    public double escrowToCoverValue(long corporationId) {
        return Queries.sum(database, """
                SELECT COALESCE(SUM(MAX(0, price * volume_remain - COALESCE(escrow, 0))), 0)
                FROM corporation_market_order
                WHERE corporation_id = ? AND is_buy_order = 1 AND state = 'active'
                """, corporationId);
    }

    public double contractsValue(long corporationId) {
        return Queries.sum(database, """
                SELECT COALESCE(SUM(COALESCE(price, 0) + COALESCE(reward, 0)), 0) FROM corporation_contract
                WHERE corporation_id = ? AND for_corporation = 1 AND status IN ('outstanding', 'in_progress')
                """, corporationId);
    }

    public double contractCollateralValue(long corporationId) {
        return Queries.sum(database, """
                SELECT COALESCE(SUM(COALESCE(collateral, 0)), 0) FROM corporation_contract
                WHERE corporation_id = ?1 AND LOWER(type) = 'courier'
                  AND ((for_corporation = 1 AND status IN ('outstanding', 'in_progress'))
                    OR (acceptor_id = ?1 AND status = 'in_progress'))
                """, corporationId);
    }

    public void saveContracts(long corporationId, List<ContractEntry> entries) {
        String closeSql = """
                UPDATE corporation_contract
                SET status = CASE WHEN status = 'outstanding' AND date_expired < ? THEN 'expired' ELSE 'closed' END
                WHERE corporation_id = ? AND status IN ('outstanding', 'in_progress')
                """;
        String now = clock.instant().toString();
        database.transaction("Failed to save the contracts of corporation " + corporationId, connection -> {
            Queries.save(connection, closeSql, ps -> {
                ps.setString(1, now);
                ps.setLong(2, corporationId);
            });
            ContractDao.save(connection, CONTRACTS, OWNER, corporationId, entries);
        });
    }

    public List<ContractRow> listContractRows() {
        String sql = """
                SELECT ct.corporation_id, co.name AS corporation_name, co.ticker, ct.contract_id, ct.type,
                       ct.status, ct.title, ct.collateral, ct.price, ct.reward, ct.volume,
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
                FROM corporation_contract ct
                JOIN corporation co ON co.corporation_id = ct.corporation_id
                LEFT JOIN entity_name_cache iss ON iss.entity_id = ct.issuer_id
                LEFT JOIN entity_name_cache asg ON asg.entity_id = ct.assignee_id
                LEFT JOIN entity_name_cache acc ON acc.entity_id = ct.acceptor_id
                LEFT JOIN location_cache sl ON sl.location_id = ct.start_location_id
                LEFT JOIN location_cache el ON el.location_id = ct.end_location_id
                ORDER BY ct.date_issued DESC
                """;
        return Queries.list(database, sql, "the corporation contracts",
                rs -> ContractDao.row(rs, Owner.corporation(rs)));
    }

    public Optional<List<ContractItemEntry>> findContractItems(long corporationId, long contractId) {
        return ContractDao.findItems(database, "the items of corporation contract " + contractId, CONTRACTS, OWNER,
                corporationId, contractId);
    }

    public void saveContractItems(long corporationId, long contractId, List<ContractItemEntry> items) {
        database.transaction("Failed to save the items of corporation contract " + contractId, connection ->
                ContractDao.saveItems(connection, CONTRACTS, OWNER, corporationId, contractId, items));
    }
}
