package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketTree;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.model.TradeHub;
import com.evefarm.service.MarketHistoryService;
import com.evefarm.service.MarketTreeService;
import com.evefarm.service.OrderBookService;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JTabbedPane;
import javax.swing.JTable;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.evefarm.model.MarketTreeFixture.MINERALS;
import static com.evefarm.model.MarketTreeFixture.PYERITE;
import static com.evefarm.model.MarketTreeFixture.PYERITE_ITEM;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.model.MarketTreeFixture.SLASHER_ITEM;
import static com.evefarm.model.MarketTreeFixture.TRITANIUM;
import static com.evefarm.model.MarketTreeFixture.TRITANIUM_ITEM;
import static com.evefarm.ui.OrderBookPaneTest.book;
import static com.evefarm.ui.OrderBookPaneTest.order;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MarketPanelTest {

    private static final MarketPlace AMARR = MarketPlace.of(TradeHub.AMARR);

    private AppContext context;
    private MarketPanel page;

    private void prepare(Map<String, String> settings) {
        try (MockedConstruction<MarketTreeService> ignoredTree = mockConstruction(MarketTreeService.class);
             MockedConstruction<OrderBookService> ignoredOrders = mockConstruction(OrderBookService.class);
             MockedConstruction<MarketHistoryService> ignoredSales = mockConstruction(MarketHistoryService.class)) {
            context = SavedMarket.open(database -> settings.forEach(new SettingsDao(database)::set));
        }
        when(context.marketTreeService.saved()).thenReturn(MarketTreeFixture.tree());
        when(context.orderBookService.read(any(), anyInt(), anyBoolean())).thenReturn(book(
                List.of(order(1, 1_500, 200, "region", null)), List.of(order(2, 10, 150, "region", null))));
    }

    private void openThePage() {
        page = inTheWindow(() -> {
            MarketPanel made = new MarketPanel(context);
            made.onFirstShown();
            made.onShown();
            return made;
        });
    }

    private void open(Map<String, String> settings) {
        prepare(settings);
        openThePage();
    }

    private String texts() {
        return String.join("|", Parts.texts(page));
    }

    private void untilItSays(String text) throws Exception {
        Parts.until(() -> texts().contains(text), this::texts);
    }

    private JTable list() {
        return Parts.all(page, JTable.class).stream().filter(table -> "Item".equals(table.getColumnName(0)))
                .findFirst().orElseThrow();
    }

    private void untilTheListHas(String header, List<String> values) throws Exception {
        Parts.until(() -> Parts.column(list(), header).equals(values), () -> Parts.column(list(), header));
    }

    private String saved(String setting) {
        return context.settingsDao.getOrDefault(setting, "");
    }

    @Test
    void theFirstTimeItAsksToChooseSomething() throws Exception {
        open(Map.of());
        untilItSays("Choose an item or a group on the left.");
        verify(context.orderBookService, never()).read(any(), anyInt(), anyBoolean());
    }

    @Test
    void whatIsNoLongerSoldIsNotOpened() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "item:123456"));
        untilItSays("Choose an item or a group on the left.");
    }

    @Test
    void theGroupShownLastIsOpenedWithTheSamePrices() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "group:" + MINERALS.id(), SettingsDao.MARKET_PLACE,
                String.valueOf(AMARR.id())));

        untilTheListHas("Lowest Sell", List.of("25.00", "5.00"));
        assertEquals(List.of("Pyerite", "Tritanium"), Parts.column(list(), "Item"));
        assertEquals(List.of("Minerals", "Minerals"), Parts.column(list(), "Group"));
        untilItSays("Prices in Amarr from ");
    }

    @Test
    void theItemShownLastIsOpenedWithItsOrders() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "item:" + RIFTER));

        untilItSays("Lowest sell order|200.00 ISK|in Jita");
        untilItSays("Orders in Jita from ");
        verify(context.orderBookService).read(MarketPlace.JITA, RIFTER, false);
    }

    @Test
    void onlyTheItemWhereTheChoiceStopsIsRead() throws Exception {
        open(Map.of());
        untilItSays("Choose an item or a group on the left.");

        runInTheWindow(() -> {
            page.show(SLASHER_ITEM);
            page.show(RIFTER_ITEM);
            page.show(TRITANIUM_ITEM);
        });

        untilItSays("200.00 ISK");
        verify(context.orderBookService).read(any(), anyInt(), anyBoolean());
        verify(context.orderBookService).read(MarketPlace.JITA, TRITANIUM, false);
        assertEquals("item:34", saved(SettingsDao.MARKET_SHOWN));
    }

    @Test
    void anotherMarketIsReadAndRemembered() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "item:" + RIFTER));
        untilItSays("200.00 ISK");

        runInTheWindow(() -> page.showIn(AMARR));

        verify(context.orderBookService, timeout(10_000)).read(AMARR, RIFTER, false);
        assertEquals(String.valueOf(AMARR.id()), saved(SettingsDao.MARKET_PLACE));
    }

    @Test
    void refreshReadsTheOrdersAgain() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "item:" + RIFTER));
        untilItSays("200.00 ISK");

        Parts.press(page, "Refresh Prices");

        verify(context.orderBookService, timeout(10_000)).read(MarketPlace.JITA, RIFTER, true);
    }

    @Test
    void theQuickbarIsYourListOfThePriceHistory() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "item:" + TRITANIUM));
        untilItSays("200.00 ISK");
        Parts.press(page, "Add to Quickbar");
        assertEquals(List.of(TRITANIUM), context.priceListService.own());
        Parts.button(page, "Remove from Quickbar");

        runInTheWindow(page::showQuickbar);
        untilTheListHas("Lowest Sell", List.of("4.00"));
        assertEquals("quickbar", saved(SettingsDao.MARKET_SHOWN));

        context.priceListService.add(PYERITE);
        runInTheWindow(page::onShown);
        untilTheListHas("Item", List.of("Pyerite", "Tritanium"));

        runInTheWindow(() -> page.toggleInQuickbar(TRITANIUM_ITEM));
        untilTheListHas("Item", List.of("Pyerite"));
        runInTheWindow(() -> page.toggleInQuickbar(PYERITE_ITEM));
        untilItSays("There is nothing in it.");
        assertEquals(List.of(), context.priceListService.own());
    }

    @Test
    void theQuickbarShownLastIsOpenedOnItsTab() throws Exception {
        open(Map.of(SettingsDao.MARKET_SHOWN, "quickbar", SettingsDao.PRICE_LIST, "35"));
        untilTheListHas("Item", List.of("Pyerite"));
        assertEquals("Quickbar", inTheWindow(() -> {
            JTabbedPane tabs = Parts.all(page, JTabbedPane.class).getFirst();
            return tabs.getTitleAt(tabs.getSelectedIndex());
        }));
    }

    @Test
    void theListOfTheMarketIsDownloadedTheFirstTime() throws Exception {
        prepare(Map.of());
        when(context.marketTreeService.saved()).thenReturn(MarketTree.EMPTY, MarketTreeFixture.tree());
        openThePage();

        untilItSays("Choose an item or a group on the left.");
        verify(context.marketTreeService).refreshIfStale();
    }

    @Test
    void aFailedDownloadCanBeTriedAgain() throws Exception {
        prepare(Map.of());
        when(context.marketTreeService.saved()).thenReturn(MarketTree.EMPTY);
        when(context.marketTreeService.refreshIfStale()).thenThrow(new IllegalStateException("no network"))
                .thenReturn(Optional.empty());
        openThePage();
        untilItSays("couldn't be downloaded - see the log.<br>Press Refresh Prices to try again.");

        doReturn(MarketTreeFixture.tree()).when(context.marketTreeService).saved();
        Parts.press(page, "Refresh Prices");

        untilItSays("Choose an item or a group on the left.");
    }

    @Test
    void aNewerListOfTheMarketKeepsWhatIsShown() throws Exception {
        prepare(Map.of(SettingsDao.MARKET_SHOWN, "group:" + MINERALS.id()));
        when(context.marketTreeService.saved()).thenReturn(MarketTreeFixture.tree(),
                new MarketTree(List.of(MINERALS), List.of(PYERITE_ITEM)));
        openThePage();

        untilTheListHas("Item", List.of("Pyerite"));
        verify(context.marketTreeService).refreshIfStale();
        assertTrue(texts().contains("Minerals"), this::texts);
    }

    @Test
    void aListThatCannotBeReadIsDownloadedAgain() throws Exception {
        prepare(Map.of());
        when(context.marketTreeService.saved()).thenThrow(new IllegalStateException("the table is damaged"))
                .thenReturn(MarketTreeFixture.tree());
        openThePage();

        untilItSays("Choose an item or a group on the left.");
    }
}
