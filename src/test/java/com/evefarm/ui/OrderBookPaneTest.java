package com.evefarm.ui;

import com.evefarm.db.dao.SettingsDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.StarMapFixture;
import com.evefarm.model.StarSystem;
import com.evefarm.model.TradeHub;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.OrderBookService.Book;
import com.evefarm.service.OrderBookService.Order;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.column.TableStyler;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingConstants;
import java.awt.Component;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class OrderBookPaneTest {

    static final StarSystem JITA = StarMapFixture.newEden().find(StarMapFixture.JITA).orElseThrow();
    private static final Instant SOON = Instant.now().plus(26, ChronoUnit.HOURS)
            .plus(30, ChronoUnit.MINUTES);

    private OrderBookPane pane;

    @BeforeEach
    void setUp() {
        pane = inTheWindow(() -> new OrderBookPane(new TableServices(mock(TableColumnStateDao.class),
                mock(SavedFilterService.class), mock(ItemIconService.class)), mock(SettingsDao.class)));
    }

    static Order order(long id, long units, double price, String range, String owner) {
        return new Order(id, 0, units, price, JITA, 60003760, "Jita IV - Moon 4", range, 1, SOON, owner);
    }

    static Book book(List<Order> sellers, List<Order> buyers) {
        return new Book(MarketPlace.JITA, MarketPlace.JITA, 34, TradeHub.JITA, sellers, buyers, Instant.EPOCH,
                List.of());
    }

    private JTable table(int side) {
        return Parts.all(pane, JTable.class).get(side);
    }

    private Component cell(int side, int row, String header) {
        JTable table = table(side);
        int column = Parts.columnIndex(table, header);
        return table.prepareRenderer(table.getCellRenderer(row, column), row, column);
    }

    @Test
    void theSellersAreAboveAndTheBuyersBelowWithTheirAmounts() {
        runInTheWindow(() -> pane.show(book(List.of(order(1, 1_500, 4.5, "region", null)),
                List.of(order(2, 10, 4.1, "1", null), order(3, 20, 4, "solarsystem", null))), true));

        assertTrue(Parts.texts(pane).containsAll(List.of("Sellers", "1 order, 1,500 units", "Buyers",
                "2 orders, 30 units")));
        assertEquals(List.of("4.50"), Parts.column(table(0), "Price"));
        assertEquals(List.of("1d 2h"), Parts.column(table(0), "Expires In"));
        assertEquals(List.of("0.9"), Parts.column(table(0), "Security"));
        assertEquals(List.of("4.10", "4.00"), Parts.column(table(1), "Price"));
        assertEquals(List.of("1 jump", "Solar System"), Parts.column(table(1), "Range"));
        assertEquals(List.of("Jita IV - Moon 4", "Jita IV - Moon 4"), Parts.column(table(1), "Location"));
    }

    @Test
    void yourOrdersStandOut() {
        runInTheWindow(() -> {
            pane.show(book(List.of(order(1, 5, 4.5, "region", null), order(2, 5, 4.6, "region", "Test Pilot")),
                    List.of()), true);
            JTable table = table(0);
            for (String column : List.of("Jumps", "Quantity", "Price", "Security", "Location", "Expires In")) {
                Component yours = cell(0, 1, column);
                assertTrue(yours.getFont().isBold(), column);
                assertNotEquals(TableStyler.rowBackground(table, 1), yours.getBackground(), column);
                Component other = cell(0, 0, column);
                assertFalse(other.getFont().isBold(), column);
                assertEquals(TableStyler.rowBackground(table, 0), other.getBackground(), column);
            }
            table.selectAll();
            assertEquals(table.getSelectionBackground(), cell(0, 1, "Price").getBackground());
            assertEquals("Your order, placed by Test Pilot",
                    table.getToolTipText(Mouse.moving(table, table.getCellRect(1, 1, true))));
            assertNull(table.getToolTipText(Mouse.moving(table, table.getCellRect(0, 1, true))));
        });
    }

    @Test
    void theWordsOfAColumnAreAllOnTheSameSide() {
        runInTheWindow(() -> {
            pane.show(book(List.of(), List.of(order(1, 5, 4.5, "5", null), order(2, 5, 4.6, "region", null))), true);

            assertEquals(SwingConstants.LEADING, ((JLabel) cell(1, 0, "Range")).getHorizontalAlignment());
            assertEquals(SwingConstants.LEADING, ((JLabel) cell(1, 1, "Range")).getHorizontalAlignment());
            assertEquals(SwingConstants.RIGHT, ((JLabel) cell(1, 0, "Quantity")).getHorizontalAlignment());
        });
    }

    @Test
    void theSecurityHasTheColorItHasOnTheMap() {
        runInTheWindow(() -> {
            pane.show(book(List.of(order(1, 5, 4.5, "region", null)), List.of()), true);

            assertEquals(StarMapColors.ofTheme().security(JITA.security()),
                    cell(0, 0, "Security").getForeground());
        });
    }

    @Test
    void anEmptySideSaysSo() {
        runInTheWindow(() -> pane.show(book(List.of(), List.of()), true));
        String texts = String.join(" ", Parts.texts(pane));
        assertTrue(texts.contains("Nobody sells it in Jita now."), texts);
        assertTrue(texts.contains("Nobody wants to buy it in Jita now."), texts);

        runInTheWindow(() -> pane.clear("Reading the orders..."));
        assertTrue(String.join(" ", Parts.texts(pane)).contains("Reading the orders..."));
        assertEquals(0, table(0).getRowCount());
    }
}
