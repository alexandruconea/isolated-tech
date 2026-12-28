package com.evefarm.db.dao;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.model.AssetEntry;
import com.evefarm.model.AssetRow;
import com.evefarm.model.BlueprintEntry;
import com.evefarm.model.BlueprintRow;
import com.evefarm.model.ContractEntry;
import com.evefarm.model.ContractItemEntry;
import com.evefarm.model.ContractRow;
import com.evefarm.model.Corporation;
import com.evefarm.model.IndustryJobEntry;
import com.evefarm.model.IndustryJobRow;
import com.evefarm.model.JournalEntry;
import com.evefarm.model.JournalRow;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;
import com.evefarm.model.Party;
import com.evefarm.model.TrackerSnapshot;
import com.evefarm.model.TransactionEntry;
import com.evefarm.model.TransactionRow;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class OwnedRowsTest {

    private static final long PILOT = 90_000_001L;
    private static final long CORPORATION = 98_000_001L;
    private static final String PILOT_NAME = "Malpais Legate";
    private static final String CORPORATION_NAME = "Deep Core Mining [DCM]";
    private static final Instant NOW = Instant.parse("2026-12-01T10:00:00Z");

    private Database database;
    private CorporationDao corporations;
    private CorporationMarketDao corporationMarket;
    private CorporationIndustryDao corporationIndustry;

    @BeforeEach
    void setUp() {
        database = new Database(":memory:");
        MigrationRunner.run(database);
        new CharacterDao(database).upsert(PILOT, PILOT_NAME, List.of(), "hash");
        corporations = new CorporationDao(database);
        corporations.saveCorporation(new Corporation(CORPORATION, "Deep Core Mining", "DCM"));
        corporationMarket = new CorporationMarketDao(database, Clock.systemUTC());
        corporationIndustry = new CorporationIndustryDao(database);
    }

    private static Party party(long id) {
        return new Party(id, "#" + id, null);
    }

    @Test
    void anAssetIsReadAsItWasSaved() {
        List<AssetEntry> assets = List.of(new AssetEntry(11, 34, 7, 60_003_760L, "Cargo", true, true, "My Box",
                "Station Container", 2.5, 17.5));

        new AssetDao(database).replaceForCharacter(PILOT, assets);
        corporations.replaceAssets(CORPORATION, assets);

        assertEquals(List.of(asset(PILOT, PILOT_NAME, false)), new AssetDao(database).listRows());
        assertEquals(List.of(asset(CORPORATION, CORPORATION_NAME, true)), corporations.listAssetRows());
    }

    private static AssetRow asset(long owner, String name, boolean corporation) {
        return new AssetRow(11, owner, name, 34, "Type #34 (Blueprint Copy)", null, null, 7,
                new AssetRow.Place(60_003_760L, "Location #60003760", null), "Station Container", "Cargo", true, 0,
                2.5, 17.5, corporation);
    }

    @Test
    void aMarketOrderIsReadAsItWasSaved() {
        MarketOrderEntry order = new MarketOrderEntry(21, 34, true, 4.5, 60, 100, 270.0, 60_003_760L,
                "2026-11-30T10:00:00Z", 90, MarketOrderRow.ACTIVE, "solarsystem", 5L);

        new MarketOrderDao(database).saveForCharacter(PILOT, List.of(order));
        corporationMarket.saveOrders(CORPORATION, List.of(new CorporationMarketDao.Order(order, 2)));

        assertEquals(List.of(order(PILOT, PILOT_NAME, false)), new MarketOrderDao(database).listRows(false));
        assertEquals(List.of(order(CORPORATION, CORPORATION_NAME + " · Wallet 2", true)),
                corporationMarket.listOrderRows(false));
    }

    private static MarketOrderRow order(long owner, String name, boolean corporation) {
        return new MarketOrderRow(21, owner, name, 34, "Type #34", null, null, true, MarketOrderRow.ACTIVE, 4.5, 60,
                100, 270.0, 60_003_760L, "Location #60003760", "2026-11-30T10:00:00Z", 90, "solarsystem", 5L, 0,
                null, null, null, null, null, null, null, null, null, corporation);
    }

    @Test
    void aContractAndItsItemsAreReadAsTheyWereSaved() {
        ContractDao contracts = new ContractDao(database);
        ContractEntry contract = new ContractEntry(31, "courier", "in_progress", "Ore run", 1_000.5, 2.5, 3.5, 4.5,
                "2026-11-20T10:00:00Z", "2026-12-20T10:00:00Z", "2026-11-25T10:00:00Z", true, 91, 92, 93, 61L, 62L);
        List<ContractItemEntry> items = List.of(new ContractItemEntry(1, 34, 5, -2, true),
                new ContractItemEntry(2, 35, 6, null, false));

        contracts.saveForCharacter(PILOT, List.of(contract));
        contracts.saveItems(PILOT, 31, items);
        corporationMarket.saveContracts(CORPORATION, List.of(contract));
        corporationMarket.saveContractItems(CORPORATION, 31, items);

        assertEquals(List.of(contract(PILOT, PILOT_NAME, false)), contracts.listRows());
        assertEquals(List.of(contract(CORPORATION, CORPORATION_NAME, true)), corporationMarket.listContractRows());
        assertEquals(Optional.of(items), contracts.findItems(PILOT, 31));
        assertEquals(Optional.of(items), corporationMarket.findContractItems(CORPORATION, 31));
    }

    private static ContractRow contract(long owner, String name, boolean corporation) {
        return new ContractRow(owner, name, 31, "courier", "in_progress", "Ore run", 1_000.5, 2.5, 3.5, 4.5,
                "2026-11-20T10:00:00Z", "2026-12-20T10:00:00Z", "2026-11-25T10:00:00Z", party(91), party(92),
                party(93), "Location #61", "Location #62", corporation);
    }

    @Test
    void anIndustryJobIsReadAsItWasSaved() {
        IndustryJobEntry job = new IndustryJobEntry(41, 1, "active", 681, 165, 12, 5_000.5, 63L, 64L,
                "2026-11-30T10:00:00Z", "2026-12-02T10:00:00Z");

        new IndustryJobDao(database).saveForCharacter(PILOT, List.of(job));
        corporationIndustry.saveJobs(CORPORATION, List.of(new CorporationIndustryDao.Job(job, 90L)));

        assertEquals(List.of(job(PILOT, PILOT_NAME, false)), new IndustryJobDao(database).listRows(Set.of(PILOT)));
        assertEquals(List.of(job(CORPORATION, CORPORATION_NAME, true)), corporationIndustry.listJobRows());
        assertEquals(List.of(new IndustryJobDao.FinishedJob(Instant.parse("2026-12-02T10:00:00Z"), 1, 681, 165, 12)),
                corporationIndustry.listOpenJobs(CORPORATION));
    }

    private static IndustryJobRow job(long owner, String name, boolean corporation) {
        return new IndustryJobRow(owner, name, 41, 1, "active", 681, "Type #681", 165, "Type #165", 12, 5_000.5,
                "Location #63", "2026-11-30T10:00:00Z", "2026-12-02T10:00:00Z", corporation);
    }

    @Test
    void aBlueprintIsReadAsItWasSaved() {
        List<BlueprintEntry> blueprints = List.of(new BlueprintEntry(51, 681, 65L, "Cargo", -2, 10, 20, 300));

        new BlueprintDao(database).replaceForCharacter(PILOT, blueprints);
        corporationIndustry.replaceBlueprints(CORPORATION, blueprints);

        assertEquals(List.of(blueprint(PILOT, PILOT_NAME, false)), new BlueprintDao(database).listRows());
        assertEquals(List.of(blueprint(CORPORATION, CORPORATION_NAME, true)),
                corporationIndustry.listBlueprintRows());
    }

    private static BlueprintRow blueprint(long owner, String name, boolean corporation) {
        return new BlueprintRow(owner, name, 51, 681, "Type #681", null, -2, 10, 20, 300, "Location #65", null,
                "Cargo", corporation);
    }

    @Test
    void aJournalEntryIsReadAsItWasSaved() {
        List<JournalEntry> journal = List.of(new JournalEntry(61, "2026-11-30T10:00:00Z", "player_donation", -5.5,
                100.5, "For the ore", "Thanks", 94, 95, 1.5, 96));

        new WalletJournalDao(database).saveForCharacter(PILOT, journal);
        corporations.saveJournal(CORPORATION, 1, journal);

        assertEquals(List.of(journal(PILOT, PILOT_NAME, false)), new WalletJournalDao(database).listRows());
        assertEquals(List.of(journal(CORPORATION, CORPORATION_NAME + " · Master Wallet", true)),
                corporations.listJournalRows());
    }

    private static JournalRow journal(long owner, String name, boolean corporation) {
        return new JournalRow(owner, name, "2026-11-30T10:00:00Z", "player_donation", -5.5, 100.5, "For the ore",
                party(94), party(95), corporation);
    }

    @Test
    void aTransactionIsReadAsItWasSaved() {
        List<TransactionEntry> transactions = List.of(new TransactionEntry(71, "2026-11-30T10:00:00Z", 34, 1_000, 4.5,
                97, 66, true, false, 61));

        new WalletTransactionDao(database).saveForCharacter(PILOT, transactions);
        corporations.saveTransactions(CORPORATION, 1, transactions);

        assertEquals(List.of(transaction(PILOT, PILOT_NAME, false)), new WalletTransactionDao(database).listRows());
        assertEquals(List.of(transaction(CORPORATION, CORPORATION_NAME + " · Master Wallet", true)),
                corporations.listTransactionRows());
    }

    private static TransactionRow transaction(long owner, String name, boolean corporation) {
        return new TransactionRow(owner, name, "2026-11-30T10:00:00Z", 34, "Type #34", null, 1_000, 4.5, party(97),
                "Location #66", true, corporation);
    }

    @Test
    void theValuesOfADayAreReadAsTheyWereSaved() {
        TrackerSnapshot pilot = new TrackerSnapshot(PILOT, NOW, 1.5, 2.5, 3.5, 4.5, 5.5, 6.5, 7.5, 8.5, 9.5, 10, 11.5,
                12.5, 13.5, false);
        TrackerSnapshot corporation = TrackerSnapshot.ofCorporation(CORPORATION, NOW, 1.5, 2.5, 4.5, 5.5, 6.5, 7.5,
                8.5, 9.5);

        new SnapshotDao(database).insert(pilot);
        new CorporationSnapshotDao(database).save(corporation, LocalDate.of(2026, 12, 1));

        assertEquals(List.of(pilot), new SnapshotDao(database).listBetween(Set.of(PILOT), NOW, NOW));
        assertEquals(List.of(corporation),
                new CorporationSnapshotDao(database).listBetween(Set.of(CORPORATION), NOW, NOW));
    }
}
