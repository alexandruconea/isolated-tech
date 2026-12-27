package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.TradeHub;
import com.evefarm.service.MarketPlaces;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import com.evefarm.ui.base.Tile;
import com.evefarm.util.DateUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.AbstractButton;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CompareMarketsPanelTest {

    private static final Instant NOON = Instant.parse("2026-12-25T12:00:00Z");

    private final AppContext context = SavedMarket.open();
    private CompareMarketsPanel page;

    @BeforeEach
    void openThePage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new CompareMarketsPanel(context, typeId -> {
            });
            page.onShown();
        });
        showsMinerals();
    }

    private JTable table() {
        return Parts.all(page, JTable.class).getFirst();
    }

    private void showsMinerals() throws Exception {
        Parts.until(() -> Parts.column(table(), "Item").equals(List.of("Tritanium", "Pyerite", "Mexallon", "Isogen")),
                () -> Parts.column(table(), "Item") + " " + Parts.texts(page));
    }

    private List<String> differences(String market) {
        int column = IntStream.range(0, table().getColumnCount())
                .filter(i -> market.equals(table().getColumnName(i))).findFirst().orElseThrow();
        return IntStream.range(0, table().getRowCount())
                .mapToObj(row -> ((ComparedPrice) table().getValueAt(row, column)).difference().toString()).toList();
    }

    private void click(AbstractButton button) throws Exception {
        SwingUtilities.invokeAndWait(button::doClick);
    }

    private Tile chip(String market) {
        return Parts.all(Parts.all(page, MarketChips.class).getFirst(), Tile.class).stream()
                .filter(chip -> Parts.texts(chip).contains(market)).findFirst().orElseThrow();
    }

    @Test
    void everyHubIsComparedToJita() {
        assertEquals(List.of("4.00", "20.00", "50.00", "30.00"), Parts.column(table(), "Jita"));
        assertEquals(List.of("+25.0%", "+25.0%", "+25.0%", "+25.0%"), differences("Amarr"));
        assertEquals(List.of("", "", "", ""), differences("Jita"));
        assertEquals("Rens", Parts.column(table(), "Buy In").getFirst());
        assertEquals("Dodixie", Parts.column(table(), "Sell In").getFirst());
    }

    @Test
    void anotherMarketCanBeTheOneComparedTo() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            Tile dodixie = chip("Dodixie");
            dodixie.setSize(dodixie.getPreferredSize());
            Mouse.click(dodixie, Mouse.at(4, 4), 1);
        });
        showsMinerals();

        assertEquals(List.of("", "", "", ""), differences("Dodixie"));
        assertEquals("-33.3%", differences("Jita").getFirst());
        assertEquals(String.valueOf(TradeHub.DODIXIE.stationId()),
                context.settingsDao.getOrDefault(SettingsDao.COMPARE_AGAINST, ""));
    }

    @Test
    void marketsCanBeTakenOutUntilTwoAreLeft() throws Exception {
        for (String market : List.of("Jita", "Hek", "Rens")) {
            click(Parts.all(chip(market), AbstractButton.class).getFirst());
        }
        showsMinerals();

        assertEquals(List.of("Amarr", "Dodixie"), Parts.all(page, MarketChips.class).getFirst().markets().stream()
                .map(MarketPlace::name).toList());
        assertEquals(List.of("", "", "", ""), differences("Amarr"), "Jita is gone, so the first one is compared to");
        assertTrue(Parts.all(chip("Amarr"), AbstractButton.class).isEmpty());
    }

    @Test
    void theMarketsOfLastTimeAreRead() {
        String theForge = String.valueOf(MarketPlaces.regionOf(MarketPlace.JITA).id());
        assertEquals(List.of("The Forge (region)", "Amarr"), MarketChips.saved(theForge + ",x,"
                + TradeHub.AMARR.stationId() + "," + theForge).stream().map(MarketPlace::toString).toList());
        assertEquals(MarketPlaces.hubs(), MarketChips.saved(""));
        assertEquals(MarketPlaces.hubs(), MarketChips.saved(theForge), "one market has nothing to be compared to");
    }

    @Test
    void theStatusSaysHowOldThePricesAreAndWhatIsMissing() {
        Prices jita = new Prices(MarketPlace.JITA, Map.of(), Map.of(), NOON, false, 0);
        Prices amarr = new Prices(MarketPlace.of(TradeHub.AMARR), Map.of(), Map.of(), NOON.plusSeconds(60), false, 3);
        Prices hek = new Prices(MarketPlace.of(TradeHub.HEK), Map.of(), Map.of(), null, true, 0);
        String from = "Prices from " + DateUtil.format(NOON) + ".";

        assertEquals(from, CompareMarketsPanel.status(List.of(jita, amarr), false));
        assertEquals(from + " Couldn't read all of Amarr - see the log.",
                CompareMarketsPanel.status(List.of(jita, amarr), true));
        assertEquals(from + " Couldn't read all of Hek - see the log.",
                CompareMarketsPanel.status(List.of(jita, hek), false));
        assertEquals("No prices could be read - see the log.", CompareMarketsPanel.status(List.of(hek), false));
    }
}
