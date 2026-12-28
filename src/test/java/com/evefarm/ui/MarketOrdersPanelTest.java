package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.MarketOrderDao;
import com.evefarm.model.MarketOrderEntry;
import com.evefarm.model.MarketOrderRow;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JTable;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MarketOrdersPanelTest {

    private static MarketOrderRow order(boolean buy, double price, long remaining, Double brokerFee) {
        return order(buy, MarketOrderRow.ACTIVE, price, remaining, brokerFee);
    }

    private static MarketOrderRow order(boolean buy, String state, double price, long remaining, Double brokerFee) {
        return new MarketOrderRow(1, 1, "Pilot", 34, "Tritanium", null, null, buy, state, price, remaining,
                remaining * 2, null, 60003760L, "Jita", null, null, null, null, 0, null, null, null, null, null,
                null, null, brokerFee, null, false);
    }

    @Test
    void theSummaryShowsWhatTheRemainingItemsAreWorth() {
        String summary = MarketOrdersPanel.summary(List.of(
                order(false, 1_000, 5, 150.0),
                order(false, 2.5, 100, null)));

        assertEquals("2 orders  ·  Total value: 5,250.00 ISK  ·  Total broker's fees: 150.00 ISK", summary);
    }

    @Test
    void sellAndBuyOrdersAreTotalledSeparately() {
        String summary = MarketOrdersPanel.summary(List.of(
                order(false, 1_000, 5, 10.0),
                order(true, 20, 10, 5.0)));

        assertEquals("2 orders  ·  Total value: 5,000.00 ISK sell, 200.00 ISK buy  ·  Total broker's fees: 15.00 ISK",
                summary);
    }

    @Test
    void closedOrdersAreCountedButNotAddedToTheTotals() {
        String summary = MarketOrdersPanel.summary(List.of(
                order(false, 1_000, 5, 10.0),
                order(false, "expired", 9_999, 0, 50.0),
                order(false, "cancelled", 9_999, 3, 50.0)));

        assertEquals("1 active order  ·  Total value: 5,000.00 ISK  ·  Total broker's fees: 10.00 ISK  ·  2 closed orders",
                summary);
    }

    @Test
    void noOrdersMeansNothingIsListed() {
        assertEquals("0 orders  ·  Total value: 0.00 ISK  ·  Total broker's fees: 0.00 ISK",
                MarketOrdersPanel.summary(List.of()));
    }

    @Test
    void aClosedOrderSaysHowItEnded() {
        assertEquals("Fulfilled", MarketOrdersTableModel.statusText(order(false, "expired", 10, 0, null)));
        assertEquals("Expired", MarketOrdersTableModel.statusText(order(false, "expired", 10, 4, null)));
        assertEquals("Cancelled", MarketOrdersTableModel.statusText(order(true, "cancelled", 10, 4, null)));
        assertEquals("Active", MarketOrdersTableModel.statusText(order(true, 10, 4, null)));
    }

    private static void save(Database database) {
        new CharacterDao(database).upsert(90_000_001L, "Trader", List.of(), "owner");
        new MarketOrderDao(database).saveForCharacter(90_000_001L, List.of(
                saved(1, false, 420_000, 5, MarketOrderRow.ACTIVE), saved(2, true, 380_000, 3, MarketOrderRow.ACTIVE),
                saved(3, false, 410_000, 0, "expired")));
    }

    private static MarketOrderEntry saved(long id, boolean buy, double price, long remaining, String state) {
        return new MarketOrderEntry(id, SavedMarket.RIFTER, buy, price, remaining, 10, null, 60_003_760L,
                "2026-12-0" + id + "T10:00:00Z", 90, state, "region", null);
    }

    private static JTable table(MarketOrdersPanel panel) {
        return Parts.all(panel, JTable.class).getFirst();
    }

    private static void untilStatusIs(MarketOrdersPanel panel, String... statuses) throws Exception {
        Parts.until(() -> Parts.column(table(panel), "Status").equals(List.of(statuses)),
                () -> Parts.column(table(panel), "Status"));
    }

    private static MarketOrdersPanel open(AppContext appContext) {
        return inTheWindow(() -> new MarketOrdersPanel(appContext.tableServices, appContext.settingsDao,
                appContext.marketOrderService, appContext.corporationService));
    }

    @Test
    void closedOrdersAreListedOnlyWhenYouAskForThem() throws Exception {
        AppContext appContext = SavedMarket.open(MarketOrdersPanelTest::save);
        MarketOrdersPanel panel = open(appContext);
        untilStatusIs(panel, "Active", "Active");

        Parts.press(panel, "Show closed orders");

        untilStatusIs(panel, "Fulfilled", "Active", "Active");
        assertTrue(Parts.texts(panel).contains("2 active orders  ·  Total value: 2,100,000.00 ISK sell, "
                + "1,140,000.00 ISK buy  ·  Total broker's fees: 0.00 ISK  ·  1 closed order"));
        untilStatusIs(open(appContext), "Fulfilled", "Active", "Active");
    }

    @Test
    void anEmptyPageSaysHowToFillIt() throws Exception {
        MarketOrdersPanel panel = open(SavedMarket.open());
        Parts.until(() -> Parts.texts(panel).contains("<html><center>No open market orders.<br>Run Update &gt; Market "
                + "Orders to read them from EVE, or tick Show closed orders to see the old ones.</center></html>"),
                () -> Parts.texts(panel));

        Parts.press(panel, "Show closed orders");

        Parts.until(() -> Parts.texts(panel).contains("<html><center>No market orders yet.<br>Run Update &gt; Market "
                + "Orders to read them from EVE.</center></html>"), () -> Parts.texts(panel));
    }

    @Test
    void theRangeOfABuyOrderIsSaidInWords() {
        assertEquals("Station", MarketOrdersTableModel.rangeInWords("station"));
        assertEquals("Solar System", MarketOrdersTableModel.rangeInWords("solarsystem"));
        assertEquals("Region", MarketOrdersTableModel.rangeInWords("region"));
        assertEquals("1 jump", MarketOrdersTableModel.rangeInWords("1"));
        assertEquals("10 jumps", MarketOrdersTableModel.rangeInWords("10"));
        assertEquals("somewhere", MarketOrdersTableModel.rangeInWords("somewhere"));
        assertEquals("", MarketOrdersTableModel.rangeInWords(null));
    }
}
