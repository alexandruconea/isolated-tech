package com.evefarm.ui;

import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.MarketQuote;
import com.evefarm.model.MarketTree.Item;
import com.evefarm.model.MarketTreeFixture;
import com.evefarm.model.TradeHub;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.MarketHistoryService;
import com.evefarm.service.MarketPriceService;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.MarketGroupPane.Listing;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JTable;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static com.evefarm.model.MarketTreeFixture.ASTERO_SKIN_ITEM;
import static com.evefarm.model.MarketTreeFixture.MARAUDERS;
import static com.evefarm.model.MarketTreeFixture.MINMATAR_FRIGATES;
import static com.evefarm.model.MarketTreeFixture.PIRATE_SKINS;
import static com.evefarm.model.MarketTreeFixture.RIFTER;
import static com.evefarm.model.MarketTreeFixture.RIFTER_ITEM;
import static com.evefarm.model.MarketTreeFixture.SLASHER;
import static com.evefarm.model.MarketTreeFixture.SLASHER_ITEM;
import static com.evefarm.model.MarketTreeFixture.VARGUR;
import static com.evefarm.model.MarketTreeFixture.VARGUR_ITEM;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.startsWith;
import static org.mockito.Mockito.after;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MarketGroupPaneTest {

    private static final MarketPlace AMARR = MarketPlace.of(TradeHub.AMARR);
    private static final Listing SMALL_SHIPS =
            new Listing("Small Ships", MINMATAR_FRIGATES, List.of(RIFTER_ITEM, SLASHER_ITEM));
    private static final Listing LARGE_SHIPS = new Listing("Large Ships", MARAUDERS, List.of(VARGUR_ITEM));

    private final MarketPriceService prices = mock(MarketPriceService.class);
    private final MarketHistoryService sales = mock(MarketHistoryService.class);
    private final MarketActions actions = mock(MarketActions.class);
    private MarketGroupPane pane;

    @BeforeEach
    void setUp() {
        pane = inTheWindow(() -> new MarketGroupPane(new TableServices(mock(TableColumnStateDao.class),
                mock(SavedFilterService.class), mock(ItemIconService.class)), prices, sales, actions));
    }

    private static Prices cost(MarketPlace place, boolean outdated, MarketQuote... quotes) {
        return new Prices(place, Arrays.stream(quotes).collect(Collectors.toMap(MarketQuote::typeId, quote -> quote)),
                Map.of(), Instant.EPOCH, outdated, 0);
    }

    private static MarketQuote quote(int typeId, double sell, Double buy) {
        return new MarketQuote(typeId, sell, sell, sell, sell, buy, buy, buy, buy, 1_500, buy == null ? 0 : 30, 7,
                buy == null ? 0 : 3, Instant.EPOCH);
    }

    private static Listing listingOf(int items) {
        return new Listing("Many Things", null, IntStream.rangeClosed(1, items)
                .mapToObj(typeId -> new Item(typeId, 1, "Thing " + typeId, 1)).toList());
    }

    private void whereverAsked(Prices answer) {
        when(prices.prices(any(MarketPlace.class), any(), any())).thenReturn(answer);
    }

    private void show(Listing listing, MarketPlace place, boolean again) {
        runInTheWindow(() -> pane.show(listing, MarketTreeFixture.tree(), place, again));
    }

    private JTable table() {
        return Parts.all(pane, JTable.class).getFirst();
    }

    private List<String> column(String header) {
        return inTheWindow(() -> Parts.column(table(), header));
    }

    private void untilTheColumnHas(String header, List<String> values) throws Exception {
        Parts.until(() -> Parts.column(table(), header).equals(values), () -> Parts.column(table(), header));
    }

    private void saysInTheEnd(String text) {
        verify(actions, timeout(10_000).atLeastOnce()).say(text);
    }

    @Test
    void everyItemHasItsPricesItsGroupAndWhatIsSoldEachDay() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0), quote(SLASHER, 300, null)));
        when(sales.dailyVolumes(eq(MarketPlace.JITA.regionId()), any())).thenReturn(Map.of(RIFTER, 12.0));

        show(SMALL_SHIPS, MarketPlace.JITA, false);

        untilTheColumnHas("Sold per Day", List.of("12", ""));
        assertEquals(List.of("Rifter", "Slasher"), column("Item"));
        assertEquals(List.of("200.00", "300.00"), column("Lowest Sell"));
        assertEquals(List.of("150.00", ""), column("Highest Buy"));
        assertEquals(List.of("25.0%", ""), column("Spread"));
        assertEquals(List.of("1,500", "1,500"), column("For Sale"));
        assertEquals(List.of("30", "0"), column("Wanted"));
        assertEquals(List.of("2,500.00 m3", "2,500.00 m3"), column("Volume"));
        assertEquals(List.of("Minmatar", "Minmatar"), column("Group"));
        String texts = String.join("|", Parts.texts(pane));
        assertTrue(texts.contains("Ships > Frigates"), texts);
        assertTrue(texts.contains("Small Ships"), texts);
        verify(actions).say("Reading the prices of 2 items in Jita...");
        verify(prices).prices(MarketPlace.JITA, List.of(RIFTER, SLASHER), Duration.ofMinutes(30));
        saysInTheEnd(MarketGroupPane.status(cost(MarketPlace.JITA, false)));
    }

    @Test
    void theSkinsHaveAnIconInTheTitleAndInTheTable() {
        whereverAsked(cost(MarketPlace.JITA, false));
        Listing skins = new Listing("Pirate SKINs", PIRATE_SKINS, List.of(ASTERO_SKIN_ITEM));

        show(SMALL_SHIPS, MarketPlace.JITA, false);

        runInTheWindow(() -> {
            pane.show(skins, MarketTreeFixture.treeWithSkins(), MarketPlace.JITA, false);

            JLabel title = Parts.all(pane, JLabel.class).stream()
                    .filter(label -> skins.name().equals(label.getText())).findFirst().orElseThrow();
            assertEquals(32, title.getIcon().getIconWidth());
            JLabel item = (JLabel) table().prepareRenderer(table().getCellRenderer(0, 0), 0, 0);
            assertEquals(ASTERO_SKIN_ITEM.name(), item.getText());
            assertEquals(ItemIconService.RENDER_SIZE, item.getIcon().getIconWidth());
        });
        assertEquals(List.of("Pirate Faction"), column("Group"));
    }

    @Test
    void whatIsSoldEachDayIsReadOnlyForGroupsOfUpToAHundred() {
        whereverAsked(cost(MarketPlace.JITA, false));
        show(listingOf(MarketGroupPane.MOST_WITH_SALES + 1), MarketPlace.JITA, false);
        saysInTheEnd(MarketGroupPane.status(cost(MarketPlace.JITA, false)));
        verify(sales, never()).dailyVolumes(anyLong(), any());

        show(listingOf(MarketGroupPane.MOST_WITH_SALES), MarketPlace.JITA, false);
        verify(sales, timeout(10_000)).dailyVolumes(eq(MarketPlace.JITA.regionId()), any());
    }

    @Test
    void thePricesOfAVeryLargeGroupAreReadOnlyWhenAskedFor() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false));
        Listing everything = listingOf(MarketGroupPane.MOST_AT_ONCE + 1);
        show(everything, MarketPlace.JITA, false);
        assertFalse(isTheTableShown());
        assertTrue(Parts.texts(pane).contains("1,001 items are sold in this group. Open one of its groups on the "
                + "left, or read the prices of all of them."), () -> Parts.texts(pane).toString());
        verify(prices, never()).prices(any(MarketPlace.class), any(), any());

        Parts.press(pane, "Read All Their Prices");
        assertTrue(isTheTableShown());
        verify(prices, timeout(10_000)).prices(eq(MarketPlace.JITA), argThat(ids -> ids.size() == 1_001), any());

        show(everything, AMARR, false);
        assertTrue(isTheTableShown());
        verify(prices, timeout(10_000)).prices(eq(AMARR), any(), any());

        show(SMALL_SHIPS, AMARR, false);
        assertTrue(isTheTableShown());
        show(everything, AMARR, false);
        assertFalse(isTheTableShown());
    }

    private boolean isTheTableShown() {
        return inTheWindow(() -> {
            Parts.layOut(pane);
            return table().getParent().getParent().getParent().isVisible();
        });
    }

    @Test
    void thePricesStayWhileNewerOnesAreRead() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0)));
        show(SMALL_SHIPS, MarketPlace.JITA, false);
        untilTheColumnHas("Lowest Sell", List.of("200.00", ""));

        CountDownLatch read = new CountDownLatch(1);
        when(prices.prices(MarketPlace.JITA, List.of(RIFTER, SLASHER), Duration.ZERO)).thenAnswer(call -> {
            read.await();
            return cost(MarketPlace.JITA, false, quote(RIFTER, 210, 150.0));
        });
        show(SMALL_SHIPS, MarketPlace.JITA, true);
        assertEquals(List.of("200.00", ""), column("Lowest Sell"));
        read.countDown();

        untilTheColumnHas("Lowest Sell", List.of("210.00", ""));
    }

    @Test
    void anotherMarketStartsWithoutTheOldPrices() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0)));
        when(sales.dailyVolumes(anyLong(), any())).thenReturn(Map.of(RIFTER, 12.0));
        show(SMALL_SHIPS, MarketPlace.JITA, false);
        untilTheColumnHas("Sold per Day", List.of("12", ""));

        when(prices.prices(eq(AMARR), any(), any())).thenThrow(new IllegalStateException("no network"));
        show(SMALL_SHIPS, AMARR, false);

        assertEquals(List.of("", ""), column("Lowest Sell"));
        assertEquals(List.of("", ""), column("Sold per Day"));
        saysInTheEnd("Couldn't read the prices - see the log.");
    }

    @Test
    void theLateAnswerOfAnotherGroupIsLeftOut() throws Exception {
        CountDownLatch read = new CountDownLatch(1);
        when(prices.prices(MarketPlace.JITA, List.of(RIFTER, SLASHER), Duration.ofMinutes(30))).thenAnswer(call -> {
            read.await();
            return cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0));
        });
        when(prices.prices(MarketPlace.JITA, List.of(VARGUR), Duration.ofMinutes(30)))
                .thenReturn(cost(MarketPlace.JITA, true, quote(VARGUR, 900, null)));
        show(SMALL_SHIPS, MarketPlace.JITA, false);
        show(LARGE_SHIPS, MarketPlace.JITA, false);
        untilTheColumnHas("Lowest Sell", List.of("900.00"));

        read.countDown();

        verify(actions, after(300).never()).say(startsWith(MarketGroupPane.status(cost(MarketPlace.JITA, false))
                + " Reading"));
        assertEquals(List.of("Vargur"), column("Item"));
    }

    @Test
    void withoutTheSalesThePricesAreStillShown() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0)));
        when(sales.dailyVolumes(anyLong(), any())).thenThrow(new IllegalStateException("no network"));

        show(SMALL_SHIPS, MarketPlace.JITA, false);

        untilTheColumnHas("Lowest Sell", List.of("200.00", ""));
        saysInTheEnd(MarketGroupPane.status(cost(MarketPlace.JITA, false))
                + " Couldn't read how many are sold each day - see the log.");
    }

    @Test
    void anEmptyListingSaysSo() {
        show(new Listing("Quickbar", null, List.of()), MarketPlace.JITA, false);

        String texts = String.join("|", Parts.texts(pane));
        assertTrue(texts.contains("Quickbar"), texts);
        assertTrue(texts.contains("There is nothing in it."), texts);
        verify(actions).say(" ");
        verifyNoInteractions(prices, sales);
    }

    @Test
    void aDoubleClickShowsTheItem() throws Exception {
        whereverAsked(cost(MarketPlace.JITA, false, quote(RIFTER, 200, 150.0)));
        show(SMALL_SHIPS, MarketPlace.JITA, false);
        untilTheColumnHas("Lowest Sell", List.of("200.00", ""));

        runInTheWindow(() -> {
            Mouse.click(table(), table().getCellRect(1, 0, true), 1);
            Mouse.click(table(), table().getCellRect(1, 0, true), 2);
        });

        verify(actions).show(SLASHER_ITEM);
    }

    @Test
    void theStatusTellsHowOldThePricesAre() {
        assertEquals("The prices in Amarr couldn't be read - see the log.",
                MarketGroupPane.status(new Prices(AMARR, Map.of(), Map.of(), null, true, 0)));
        assertTrue(MarketGroupPane.status(cost(AMARR, false)).startsWith("Prices in Amarr from "));
        assertTrue(MarketGroupPane.status(cost(AMARR, true)).endsWith(". Couldn't read newer ones - see the log."));
    }
}
