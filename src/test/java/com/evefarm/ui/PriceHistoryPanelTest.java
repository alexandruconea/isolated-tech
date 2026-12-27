package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.model.MarketPlace;
import com.evefarm.model.PriceDay;
import com.evefarm.service.PriceGroup;
import com.evefarm.service.PriceHistoryService.Histories;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PriceHistoryPanelTest {

    private static final MarketPlace THE_FORGE = MarketPlace.region(10_000_002, "The Forge");

    private final AppContext context = SavedMarket.open();
    private PriceHistoryPanel page;

    @BeforeEach
    void openThePage() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new PriceHistoryPanel(context);
            page.onShown();
        });
        shows("Tritanium", PriceGroup.MINERALS);
    }

    private JTable list() {
        return Parts.all(page, JTable.class).getFirst();
    }

    private JComboBox<?> groups() {
        return Parts.all(page, JComboBox.class).stream()
                .filter(combo -> combo.getSelectedItem() instanceof PriceGroup).findFirst().orElseThrow();
    }

    private void shows(String item, PriceGroup group) throws Exception {
        Parts.until(() -> group == groups().getSelectedItem() && Parts.texts(page).contains(item)
                && Parts.texts(page).contains("Average price")
                && Parts.texts(page).stream().anyMatch(text -> text.startsWith("Trades in The Forge up to ")),
                () -> groups().getSelectedItem() + " " + Parts.texts(page));
    }

    @Test
    void theFirstItemOfTheListIsOpened() {
        assertEquals(List.of("Tritanium", "Pyerite", "Mexallon", "Isogen"), Parts.column(list(), "Item"));
        assertEquals(List.of("4.00", "20.00", "50.00", "30.00"), Parts.column(list(), "Price"));
        assertEquals(List.of("+0.0%", "+0.0%", "+0.0%", "+0.0%"), Parts.column(list(), "7 Days"));
        assertEquals(0, list().getSelectedRow());
        assertTrue(Parts.texts(page).contains("4.00 ISK"), () -> Parts.texts(page).toString());
    }

    @Test
    void anItemOpenedFromAnotherPageIsShownInItsOwnGroup() throws Exception {
        SwingUtilities.invokeAndWait(() -> page.open(62516));
        shows("Compressed Veldspar", PriceGroup.ORE);
        assertEquals("Compressed Veldspar", list().getValueAt(list().getSelectedRow(), 0).toString());
        assertEquals(List.of(), context.priceListService.own());
    }

    @Test
    void anItemThatIsInNoGroupGoesIntoYourList() throws Exception {
        JTextField find = Parts.all(page, JTextField.class).stream()
                .filter(field -> "Any item sold on the market. One that is in none of the lists goes into yours"
                        .equals(field.getToolTipText())).findFirst().orElseThrow();
        Parts.until(() -> {
            find.setText("rifter");
            find.postActionEvent();
            return "".equals(find.getText());
        }, find::getText);
        shows("Rifter", PriceGroup.YOURS);
        assertEquals(List.of(SavedMarket.RIFTER), context.priceListService.own());

        SwingUtilities.invokeAndWait(() -> Parts.button(page, "Remove from Your List").doClick());

        Parts.until(() -> list().getRowCount() == 0, () -> Parts.column(list(), "Item"));
        assertEquals(List.of(), context.priceListService.own());
    }

    @Test
    void theStatusSaysUpToWhenTheTradesAreKnown() {
        PriceDay day = new PriceDay(LocalDate.of(2026, 12, 24), 4, 5, 3, 100, 9);
        assertEquals("Trades in The Forge up to 2026-12-24.", PriceHistoryPanel.status(THE_FORGE,
                new Histories(List.of(34, 35), Map.of(34, List.of(day), 35, List.of()), Set.of())));
        assertEquals("Nothing here was traded in The Forge lately. Couldn't read 1 of the items - see the log.",
                PriceHistoryPanel.status(THE_FORGE, new Histories(List.of(34), Map.of(), Set.of(34))));
    }
}
