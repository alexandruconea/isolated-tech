package com.evefarm.db;

import com.evefarm.db.dao.AssetDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.ItemTypeDao;
import com.evefarm.db.dao.WalletJournalDao;
import com.evefarm.db.dao.WalletTransactionDao;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.sqlite.ProgressHandler;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IndexesTest {

    private static final long PILOT = 90_000_001L;
    private static final int ROWS = 3_000;

    private Database database;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, "Malpais Legate", List.of(), "owner");
    }

    private record Index(String table, String name, boolean ownIndex, String columns) {
        boolean repeats(Index other) {
            return ownIndex && !name.equals(other.name) && table.equals(other.table)
                    && other.columns.startsWith(columns);
        }
    }

    @Test
    void noIndexRepeatsTheBeginningOfAnother() throws SQLException {
        List<Index> indexes = new ArrayList<>();
        try (Statement statement = database.connection().createStatement();
             ResultSet rs = statement.executeQuery("""
                     SELECT t.name AS in_table, i.name AS index_name, i.origin,
                            group_concat(c.name || ' ' || c.coll || ' ' || c."desc" || ',', ''
                                         ORDER BY c.seqno) AS columns
                     FROM sqlite_master t
                     JOIN pragma_index_list(t.name) i
                     JOIN pragma_index_xinfo(i.name) c
                     WHERE t.type = 'table' AND i.partial = 0 AND c.key = 1
                     GROUP BY t.name, i.name
                     """)) {
            while (rs.next()) {
                indexes.add(new Index(rs.getString("in_table"), rs.getString("index_name"),
                        rs.getString("origin").equals("c"), rs.getString("columns")));
            }
        }

        assertTrue(indexes.size() > 50, "found only " + indexes);
        assertEquals(List.of(), indexes.stream().filter(index -> indexes.stream().anyMatch(index::repeats)).toList());
    }

    @Test
    void aFewRowsAreFoundWithoutReadingTheWholeTable() throws SQLException {
        fill("wallet_journal_entry(character_id, entry_id, date, ref_type, amount, balance, first_party_id, "
                + "second_party_id)", PILOT + ", i, " + aMinuteApart() + ", 'market_transaction', -5, 5, 7, 8");
        fill("wallet_transaction(character_id, transaction_id, date, type_id, quantity, price, location_id, is_buy, "
                + "is_personal, journal_ref_id)", PILOT + ", i, " + aMinuteApart() + ", 34, 1, 5, 60003760, 0, 0, i");
        fill("asset_archive(character_id, month, captured_at, item_id, type_id, quantity)",
                PILOT + ", '2026-04', '2026-04-30T10:00:00Z', i, 34, 1");
        fill("sde_item_type(type_id, type_name)", "i, 'Item ' || i");
        try (Statement statement = database.connection().createStatement()) {
            statement.execute("UPDATE wallet_journal_entry SET ref_type = 'lp_store' WHERE entry_id = 70");
            statement.execute("UPDATE wallet_journal_entry SET ref_type = 'agent_mission_reward' WHERE entry_id = 80");
        }
        WalletJournalDao journal = new WalletJournalDao(database);
        WalletTransactionDao transactions = new WalletTransactionDao(database);

        assertEquals(70, withoutReadingAll(journal::findLpStorePayments).getFirst().entryId());
        assertEquals(7, withoutReadingAll(journal::findMissionAgents).getFirst().agentId());
        assertEquals(Map.of(34, 10L), withoutReadingAll(() -> transactions.soldUnits(
                Instant.parse("2026-04-01T00:20:00Z"), Instant.parse("2026-04-01T00:30:00Z"))));
        assertEquals("2026-04", withoutReadingAll(new AssetDao(database)::listArchivedMonths).getFirst().month());
        assertEquals(12, withoutReadingAll(() -> new ItemTypeDao(database).findByNames(List.of("ITEM 12")))
                .get("item 12").typeId());
    }

    private static String aMinuteApart() {
        return "strftime('%Y-%m-%dT%H:%M:%SZ', '2026-04-01', i || ' minutes')";
    }

    private void fill(String columns, String values) throws SQLException {
        try (Statement statement = database.connection().createStatement()) {
            statement.execute("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < " + ROWS + ") "
                    + "INSERT INTO " + columns + " SELECT " + values + " FROM n");
        }
    }

    private <T> T withoutReadingAll(Supplier<T> read) throws SQLException {
        AtomicInteger steps = new AtomicInteger();
        ProgressHandler.setHandler(database.connection(), 1, new ProgressHandler() {
            @Override
            protected int progress() {
                steps.incrementAndGet();
                return 0;
            }
        });
        try {
            T found = read.get();
            assertTrue(steps.get() > 0 && steps.get() < ROWS, "SQLite took " + steps + " steps for " + found);
            return found;
        } finally {
            ProgressHandler.clearHandler(database.connection());
        }
    }
}
