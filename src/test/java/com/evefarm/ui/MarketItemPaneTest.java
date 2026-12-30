package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.esi.dto.MarketOrderDto;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.model.TradeHub;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.OrderBookService;
import com.evefarm.service.OrderBookService.Book;
import com.evefarm.service.PriceHistoryService;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.service.TradeHubService;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN_ITEM;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.model.MarketTreeFixture.SLASHER_ITEM;
import static com.evefarm.ui.OrderBookPaneTest.book;
import static com.evefarm.ui.OrderBookPaneTest.order;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MarketItemPaneTest {

    private static final MarketPlace AMARR = MarketPlace.of(TradeHub.AMARR);
    private static final Book SOLD_AND_WANTED = book(List.of(order(1, 1_500, 200, "region", null)),
            List.of(order(2, 10, 150, "region", null), order(3, 30, 140, "region", null)));

    private final OrderBookService orderBookService = mock(OrderBookService.class);
    private final PriceHistoryService priceHistoryService = mock(PriceHistoryService.class);
    private final TradeHubService tradeHubService = mock(TradeHubService.class);
    private final MarketActions actions = mock(MarketActions.class);
    private MarketItemPane pane;

    @BeforeEach
    void setUp() {
        when(orderBookService.read(any(), anyInt(), anyBoolean())).thenReturn(SOLD_AND_WANTED);
        Histories nothing = new Histories(List.of(), Map.of(), Set.of());
        when(priceHistoryService.saved(anyLong(), any(), any())).thenReturn(nothing);
        when(priceHistoryService.read(anyLong(), any(), any(), any())).thenReturn(nothing);
        SettingsDao settings = mock(SettingsDao.class);
        when(settings.getEnum(any(), any())).thenReturn(Optional.empty());
        when(settings.getOrDefault(any(), any())).thenReturn("");
        pane = inTheWindow(() -> new MarketItemPane(new TableServices(mock(TableColumnStateDao.class),
                mock(SavedFilterService.class), mock(ItemIconService.class)), settings, orderBookService,
                priceHistoryService, tradeHubService, actions));
    }

    private void show(Item item, MarketPlace place, boolean again) {
        runInTheWindow(() -> pane.show(item, MarketTreeFixture.treeWithSkins(), place, false, again));
    }

    private String texts() {
        return String.join("|", Parts.texts(pane));
    }

    private void untilItSays(String text) throws Exception {
        Parts.until(() -> texts().contains(text), this::texts);
    }

    private void openTab(String title) {
        runInTheWindow(() -> {
            JTabbedPane tabs = Parts.all(pane, JTabbedPane.class).getFirst();
            tabs.setSelectedIndex(tabs.indexOfTab(title));
        });
    }

    @Test
    void anItemShowsWhatItsOrdersAskAndOffer() throws Exception {
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        untilItSays("200.00 ISK");

        String texts = texts();
        assertTrue(texts.contains("Rifter|"), texts);
        assertTrue(texts.contains("Ships > Frigates > Minmatar"), texts);
        assertTrue(texts.contains("Lowest sell order|200.00 ISK|in Jita"), texts);
        assertTrue(texts.contains("Highest buy order|150.00 ISK|in Jita"), texts);
        assertTrue(texts.contains("Spread|25.0%|50 ISK"), texts);
        assertTrue(texts.contains("For sale|1.5K|1 order"), texts);
        assertTrue(texts.contains("Wanted|40|2 orders"), texts);
        verify(actions).say("Reading the orders of Rifter in Jita...");
        verify(actions).say(MarketItemPane.status("Rifter", SOLD_AND_WANTED));
    }

    @Test
    void aSmallPaneLeavesOutTheNotes() throws Exception {
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        untilItSays("|200.00 ISK|in Jita|");

        runInTheWindow(() -> pane.setSize(500, 500));
        Parts.until(() -> texts().contains("|200.00 ISK|Highest buy order|"), this::texts);
    }

    @Test
    void aSkinHasAnIconInTheTitle() {
        show(ASTERO_SKIN_ITEM, MarketPlace.JITA, false);

        JLabel title = Parts.all(pane, JLabel.class).stream()
                .filter(label -> ASTERO_SKIN_ITEM.name().equals(label.getText())).findFirst().orElseThrow();
        assertEquals(32, title.getIcon().getIconWidth());
        assertTrue(texts().contains("Ship SKINs > Small Ships > Pirate Faction"), texts());
    }

    @Test
    void theHistoryAndTheHubsAreReadOnlyWhenTheirTabIsOpened() throws Exception {
        TradeHubService.Market jita = new TradeHubService.Market(TradeHub.JITA, List.of(), Map.of(), 5.0, null, null);
        when(tradeHubService.markets(RIFTER, null)).thenReturn(List.of(jita));
        show(RIFTER_ITEM, AMARR, false);
        untilItSays("200.00 ISK");
        verify(priceHistoryService, never()).saved(anyLong(), any(), any());
        verify(tradeHubService, never()).markets(anyInt(), any());

        openTab("Price History");
        untilItSays("It wasn't sold in Domain in the last year.");
        verify(priceHistoryService).read(eq(AMARR.regionId()), eq(List.of(RIFTER)), any(), any());

        openTab("Trade Hubs");
        untilItSays("Nobody sells it there.");
    }

    @Test
    void aDoubleClickOnAHubShowsItsOrders() throws Exception {
        TradeHubService.Market amarr =
                new TradeHubService.Market(TradeHub.AMARR, List.of(), Map.of(), 5.0, null, null);
        when(tradeHubService.markets(RIFTER, null)).thenReturn(List.of(amarr));
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        openTab("Trade Hubs");
        JTable hubs = Parts.all(pane, JTable.class).getLast();
        Parts.until(() -> hubs.getRowCount() == 1, this::texts);

        runInTheWindow(() -> {
            Mouse.click(hubs, hubs.getCellRect(0, 0, true), 1);
            Mouse.click(hubs, hubs.getCellRect(0, 0, true), 2);
        });

        verify(actions).showIn(AMARR);
        assertEquals(0, Parts.all(pane, JTabbedPane.class).getFirst().getSelectedIndex());
    }

    @Test
    void plexHasOneMarketEverywhere() throws Exception {
        Item plex = new Item(MarketPlace.PLEX, 1, "PLEX", 0);
        show(plex, AMARR, false);
        openTab("Trade Hubs");
        untilItSays("PLEX has one market for all of New Eden, not one in each trade hub.");
        verify(tradeHubService, never()).markets(anyInt(), any());

        openTab("Price History");
        untilItSays("It wasn't sold in New Eden in the last year.");
    }

    @Test
    void theNamesOfTheStructuresComeLater() throws Exception {
        Book unnamed = new Book(MarketPlace.JITA, MarketPlace.JITA, RIFTER, TradeHub.JITA, List.of(), List.of(),
                Instant.EPOCH, List.of(1L, 2L));
        when(orderBookService.read(any(), anyInt(), anyBoolean())).thenReturn(unnamed);
        when(orderBookService.withMoreNames(unnamed)).thenReturn(Optional.of(SOLD_AND_WANTED));

        show(RIFTER_ITEM, MarketPlace.JITA, false);

        untilItSays("200.00 ISK");
        verify(orderBookService, never()).withMoreNames(SOLD_AND_WANTED);
    }

    @Test
    void whatCannotBeReadIsSaidAndWhatWasReadBeforeStays() throws Exception {
        when(orderBookService.read(any(), anyInt(), anyBoolean())).thenThrow(new IllegalStateException("no network"));
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        untilItSays("Couldn't read the orders - see the log.");
        verify(actions).say("Couldn't read the orders of Rifter - see the log.");

        doReturn(SOLD_AND_WANTED).doThrow(new IllegalStateException("no network")).when(orderBookService)
                .read(any(), anyInt(), anyBoolean());
        show(RIFTER_ITEM, MarketPlace.JITA, true);
        untilItSays("200.00 ISK");
        show(RIFTER_ITEM, MarketPlace.JITA, true);
        verify(actions, timeout(5_000).times(2)).say("Couldn't read the orders of Rifter - see the log.");
        assertTrue(texts().contains("200.00 ISK"));
        assertEquals(1, inTheWindow(() -> Parts.all(pane, JTable.class).getFirst().getRowCount()));

        show(SLASHER_ITEM, MarketPlace.JITA, false);
        untilItSays("Couldn't read the orders - see the log.");
    }

    @Test
    void theButtonSaysWhetherTheItemIsInTheQuickbar() {
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        Parts.press(pane, "Add to Quickbar");
        verify(actions).toggleInQuickbar(RIFTER_ITEM);

        runInTheWindow(() -> pane.showKept(true));
        Parts.press(pane, "Remove from Quickbar");
    }

    @Test
    void theStatusTellsWhereTheOrdersAreFrom() {
        Book jita = book(List.of(), List.of());
        MarketPlace forge = MarketPlace.region(10000002, "The Forge");
        Book region = new Book(forge, forge, RIFTER, TradeHub.JITA, List.of(), List.of(), jita.readAt(), List.of());
        Book plex = new Book(MarketPlace.JITA, MarketPlace.JITA.whereSold(MarketPlace.PLEX), MarketPlace.PLEX,
                TradeHub.JITA, List.of(), List.of(), jita.readAt(), List.of());

        assertTrue(MarketItemPane.status("Rifter", jita).startsWith("Orders in Jita from "));
        assertTrue(MarketItemPane.status("Rifter", jita).endsWith("you can sell to from its station."));
        assertTrue(MarketItemPane.status("Rifter", region).startsWith("Orders in The Forge from "));
        assertTrue(MarketItemPane.status("Rifter", region).endsWith(" Jumps are counted from Jita."));
        assertTrue(MarketItemPane.status("PLEX", plex).startsWith("PLEX has one market for all of New Eden."));
    }

    @Test
    void theHubsOfTheItemBeforeAreNotShownForPlex() throws Exception {
        CountDownLatch read = new CountDownLatch(1);
        when(tradeHubService.markets(RIFTER, null)).thenAnswer(call -> {
            read.await();
            return List.of(new TradeHubService.Market(TradeHub.JITA, List.of(), Map.of(), 5.0, null, null));
        });
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        openTab("Trade Hubs");
        untilItSays("Reading the markets of Jita, Amarr, Dodixie, Hek and Rens...");
        show(new Item(MarketPlace.PLEX, 1, "PLEX", 0), MarketPlace.JITA, false);
        untilItSays("PLEX has one market for all of New Eden");

        read.countDown();

        Thread.sleep(300);
        assertEquals(0, inTheWindow(() -> Parts.all(pane, JTable.class).getLast().getRowCount()));
    }

    @Test
    void theBestHubsAreInBold() throws Exception {
        when(tradeHubService.markets(RIFTER, null)).thenReturn(List.of(hub(TradeHub.JITA, 200, 150),
                hub(TradeHub.AMARR, 190, 120)));
        show(RIFTER_ITEM, MarketPlace.JITA, false);
        openTab("Trade Hubs");
        untilItSays("It is cheapest in Amarr, 190.00 ISK. The buyers pay the most in Jita, 150.00 ISK.");

        JTable hubs = Parts.all(pane, JTable.class).getLast();
        assertEquals(List.of(false, true), bold(hubs, "Lowest Sell"));
        assertEquals(List.of(true, false), bold(hubs, "Highest Buy"));
        assertEquals(List.of(false, false), bold(hubs, "Market"));
    }

    private static TradeHubService.Market hub(TradeHub hub, double sell, double buy) {
        return new TradeHubService.Market(hub, List.of(orderIn(hub, sell, false), orderIn(hub, buy, true)),
                Map.of(), 5.0, null, null);
    }

    private static MarketOrderDto orderIn(TradeHub hub, double price, boolean wanted) {
        return new MarketOrderDto((long) price, RIFTER, 10, 10, price, wanted, null, null, hub.stationId(), null, 90,
                "station", null, null, null, false, null);
    }

    private static List<Boolean> bold(JTable table, String header) {
        return inTheWindow(() -> {
            int column = Parts.columnIndex(table, header);
            return IntStream.range(0, table.getRowCount()).mapToObj(row -> table
                    .prepareRenderer(table.getCellRenderer(row, column), row, column).getFont().isBold()).toList();
        });
    }
}
