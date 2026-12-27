package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.MarketPrice;
import com.evefarm.model.OrePlace.Space;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.StarMap.Place;
import com.evefarm.service.MarketPriceService.Prices;
import com.evefarm.service.PlanetAnalysis.Selling;
import com.evefarm.service.PlanetPlanService.Extraction;
import com.evefarm.service.PlanetPlanService.Situation;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JDialog;
import javax.swing.JSpinner;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Rectangle;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

class PlanetDialogsTest {

    private static final int COOLANT = SavedPlanets.id("Coolant");

    private static final class Plan implements Planning {

        private PlanetPlanSetup setup = PlanetPlanSetup.USUAL;

        @Override
        public PlanetPlanSetup setup() {
            return setup;
        }

        @Override
        public void change(UnaryOperator<PlanetPlanSetup> how) {
            setup = how.apply(setup);
        }
    }

    private final AppContext context = SavedPlanets.open();
    private final Situation situation = context.planetPlanService.situation();
    private final Plan plan = new Plan();
    private JDialog dialog;

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
    }

    private void with(Supplier<JDialog> opened, Consumer<JDialog> check) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            JDialog shown = opened.get();
            try {
                check.accept(shown);
            } finally {
                shown.dispose();
            }
        });
    }

    @Test
    void theCharactersWhoBuildAreChosen() throws Exception {
        with(() -> new PlanetCharactersDialog(null, context.tableServices, situation, plan), shown -> {
            JTable table = Parts.all(shown, JTable.class).getFirst();
            assertEquals(List.of("Novice", "Pilot"), Parts.column(table, "Character"));
            assertEquals(List.of("0 of 2", "0 of 6"), Parts.column(table, "Colonies"));
            assertEquals(List.of("II", "V"), Parts.column(table, "Command Center Upgrades"));
            table.setValueAt(false, 0, 0);
            Parts.all(shown, JSpinner.class).getFirst().setValue(3);
            Parts.button(shown, "Count the colonies I have as free, to build everything anew").doClick();
            Parts.button(shown, "Save").doClick();
        });

        assertEquals(Set.of(SavedPlanets.NOVICE), plan.setup.leftOutCharacters());
        assertEquals(3, plan.setup.extraCharacters());
        assertTrue(plan.setup.startOver());
    }

    @Test
    void theExtractionIsOnlySavedWhereItWasChanged() throws Exception {
        with(() -> new PlanetExtractionDialog(null, situation, plan), shown -> {
            List<JSpinner> spinners = Parts.all(shown, JSpinner.class);
            assertEquals(Space.values().length + 1, spinners.size());
            assertEquals(1_500.0, spinners.getFirst().getValue());
            spinners.get(1).setValue(2_100.0);
            spinners.getLast().setValue(12.5);
            Parts.button(shown, "Save").doClick();
        });

        assertEquals(Map.of(Space.LOW, 2_100.0), plan.setup.perHead());
        assertEquals(0.125, plan.setup.ownersTax(), 1e-9);
    }

    @Test
    void cancellingChangesNothing() throws Exception {
        with(() -> new PlanetExtractionDialog(null, situation, plan), shown -> {
            Parts.all(shown, JSpinner.class).getFirst().setValue(9.0);
            Parts.button(shown, "Cancel").doClick();
        });

        assertEquals(PlanetPlanSetup.USUAL, plan.setup);
    }

    @Test
    void whatIsMeasuredIsToldFromAGuess() {
        assertEquals("1,234 measured from 2 extractors of yours",
                PlanetExtractionDialog.describe(new Extraction(1_234.4, 2)));
        assertEquals("2,500 is a guess, as you have no extractors there",
                PlanetExtractionDialog.describe(new Extraction(2_500, 0)));
    }

    private JTable constellations(PlanetPlanSetup setup, List<Place> chosen) throws Exception {
        SwingUtilities.invokeAndWait(() -> dialog = new ConstellationsDialog(null, context.tableServices,
                context.settingsDao, context.planetPlanService, situation, setup,
                new Selling(Prices.NONE, MarketPrice.TRADED, 0), chosen::add));
        return Parts.all(dialog, JTable.class).getFirst();
    }

    @Test
    void theConstellationsAreComparedForTheProduct() throws Exception {
        List<Place> chosen = new ArrayList<>();
        JTable table = constellations(PlanetPlanSetup.USUAL.making(COOLANT, null), chosen);
        try {
            Parts.until(() -> Parts.column(table, "Makes per Day").stream().allMatch(made -> !made.isEmpty())
                    && table.getRowCount() == 2, () -> Parts.column(table, "Makes per Day"));
            assertEquals("Okakuola", Parts.column(table, "Constellation").getFirst(), "low-sec gives more");
            assertEquals(List.of("2", "0"), Parts.column(table, "Jumps"), "counted from Jita");
            assertEquals(List.of("0.3", "0.9"), Parts.column(table, "Lowest Security"));
            assertFalse(Parts.button(dialog, "Choose").isEnabled());

            SwingUtilities.invokeAndWait(() -> {
                table.setSize(table.getPreferredSize());
                Rectangle cell = table.getCellRect(1, 0, true);
                Mouse.click(table, cell, 1);
                Mouse.click(table, cell, 2);
            });

            assertEquals(List.of("Kimotoro"), chosen.stream().map(Place::name).toList());
        } finally {
            SwingUtilities.invokeAndWait(dialog::dispose);
        }
    }

    @Test
    void theListIsNarrowedToOneKindOfSpaceAndCountsJumpsFromAnySystem() throws Exception {
        List<Place> chosen = new ArrayList<>();
        JTable table = constellations(PlanetPlanSetup.USUAL, chosen);
        try {
            Parts.until(() -> table.getRowCount() == 2, table::getRowCount);
            SwingUtilities.invokeAndWait(() -> {
                JTextField from = Parts.all(dialog, JTextField.class).stream()
                        .filter(field -> "Count the jumps from this system".equals(field.getToolTipText()))
                        .findFirst().orElseThrow();
                from.setText("Tama");
                from.postActionEvent();
                Parts.all(dialog, JComboBox.class).stream()
                        .filter(combo -> "Everywhere".equals(combo.getSelectedItem())).findFirst().orElseThrow()
                        .setSelectedItem(Space.HIGH);
            });

            Parts.until(() -> Parts.column(table, "Constellation").equals(List.of("Kimotoro")),
                    () -> Parts.column(table, "Constellation"));
            assertEquals(List.of("1"), Parts.column(table, "Jumps"));
            assertEquals("Tama", context.settingsDao.getOrDefault(SettingsDao.PLANET_JUMPS_FROM, ""));
            assertEquals("HIGH", context.settingsDao.getOrDefault(SettingsDao.PLANET_SPACE, ""));
        } finally {
            SwingUtilities.invokeAndWait(dialog::dispose);
        }
    }
}
