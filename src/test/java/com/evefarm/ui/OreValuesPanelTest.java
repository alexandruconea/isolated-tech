package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class OreValuesPanelTest {

    private final AppContext context = SavedMarket.open();
    private final List<Integer> opened = new ArrayList<>();
    private OreValuesPanel page;

    @BeforeEach
    void openThePage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new OreValuesPanel(context, opened::add);
            page.setSize(1_400, 800);
            page.onShown();
        });
        ores("Scordite", "Veldspar", "Omber");
    }

    private JTable table() {
        return Parts.all((Container) tabs().getSelectedComponent(), JTable.class).getFirst();
    }

    private JTabbedPane tabs() {
        return Parts.all(page, JTabbedPane.class).getFirst();
    }

    private void ores(String... names) throws Exception {
        Parts.until(() -> Parts.column(table(), table().getColumnName(0)).equals(List.of(names)),
                () -> Parts.column(table(), table().getColumnName(0)) + " " + Parts.texts(page));
    }

    @Test
    void theOreThatBringsMostComesFirstForTheAmountChosen() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Compressed", Parts.column(table(), "Best Way").getFirst());
            assertTrue(Parts.texts(page).stream().anyMatch(text -> text.startsWith("Prices of Jita from ")),
                    () -> Parts.texts(page).toString());
        });
        double perMetre = Double.parseDouble(Parts.column(table(), "ISK/m3").getFirst().replace(",", ""));
        double raw = value("Raw");

        SwingUtilities.invokeAndWait(() -> Parts.all(page, JSpinner.class).getFirst().setValue(20_000.0));

        Parts.until(() -> value("Raw") == 2 * raw, () -> Parts.column(table(), "Raw"));
        assertEquals(perMetre, Double.parseDouble(Parts.column(table(), "ISK/m3").getFirst().replace(",", "")), 0.01);
        assertEquals("20000.0", context.settingsDao.getOrDefault(SettingsDao.ORE_AMOUNT, ""));
    }

    private double value(String column) {
        return Double.parseDouble(Parts.column(table(), column).get(1).replace(",", ""));
    }

    @Test
    void onlyWhatIsFoundWhereYouMineIsListed() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            for (String space : List.of("High-sec", "Low-sec", "Null-sec", "Wormholes")) {
                Parts.button(page, space).doClick();
            }
        });
        Parts.until(() -> table().getRowCount() == 0, () -> Parts.column(table(), "Ore"));
        assertEquals("POCHVEN", context.settingsDao.getOrDefault(SettingsDao.ORE_SPACES, ""));

        SwingUtilities.invokeAndWait(() -> Parts.button(page, "High-sec").doClick());
        Parts.until(() -> Parts.column(table(), "Ore").contains("Veldspar"), () -> Parts.column(table(), "Ore"));
    }

    @Test
    void theOtherKindsHaveTheirOwnTabs() throws Exception {
        SwingUtilities.invokeAndWait(() -> tabs().setSelectedIndex(1));
        ores("Clear Icicle");
        SwingUtilities.invokeAndWait(() -> tabs().setSelectedIndex(2));
        ores("Zeolites");
        SwingUtilities.invokeAndWait(() -> tabs().setSelectedIndex(3));
        ores("Fullerite-C50");
        SwingUtilities.invokeAndWait(() -> assertFalse(Parts.button(page, "Improved grades").isVisible(),
                "gas has no grades"));
        assertEquals("3", context.settingsDao.getOrDefault(SettingsDao.ORE_TAB, ""));
    }

    @Test
    void aDoubleClickOpensThePriceHistory() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JTable table = table();
            table.setSize(table.getPreferredSize());
            Rectangle cell = table.getCellRect(1, 0, true);
            Mouse.click(table, cell, 1);
            assertEquals(List.of(), opened);
            Mouse.click(table, cell, 2);
        });
        assertEquals(List.of(1230), opened);
    }
}
