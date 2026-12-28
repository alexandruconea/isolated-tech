package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.model.PlanetTier;
import com.evefarm.model.PlanetType;
import com.evefarm.service.PlanetAtlas;
import com.evefarm.ui.base.Mouse;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JCheckBox;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JSpinner;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.awt.Container;
import java.awt.Rectangle;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetPlannerPanelTest {

    private static final int MAKE = 0;
    private static final int PLAN = 1;
    private static final int PLACE = 2;
    private static final int COOLANT = SavedPlanets.id("Coolant");
    private static final int WATER = SavedPlanets.id("Water");

    private AppContext context = SavedPlanets.open();
    private PlanetPlannerPanel page;

    private void open() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new PlanetPlannerPanel(context);
            page.setSize(1_400, 900);
            page.onShown();
        });
    }

    private void open(PlanetPlanSetup setup) throws Exception {
        context.planetPlanService.save(setup);
        open();
    }

    private Container tab(int index) {
        return (Container) tabs().getComponentAt(index);
    }

    private JTabbedPane tabs() {
        return Parts.all(page, JTabbedPane.class).getFirst();
    }

    private JTable table(int tab, int index) {
        return Parts.all(tab(tab), JTable.class).get(index);
    }

    private void says(int tab, String text) throws Exception {
        Parts.until(() -> Parts.texts(tab(tab)).stream().anyMatch(shown -> shown.contains(text)),
                () -> Parts.texts(tab(tab)));
    }

    private PlanetPlanSetup saved() {
        return context.planetPlanService.setup();
    }

    @Test
    void withoutAPlaceItAsksForOne() throws Exception {
        open();

        for (int tab : List.of(MAKE, PLAN, PLACE)) {
            says(tab, "Choose above where your colonies are going to be");
        }
    }

    @Test
    void whenNothingCanBeReadItSaysSo() throws Exception {
        context = SavedMarket.open();
        open();

        for (int tab : List.of(MAKE, PLAN, PLACE)) {
            says(tab, "be read from EVE's data");
        }
    }

    @Test
    void whatCanBeMadeInThePlaceIsListedFromTheBestDown() throws Exception {
        open();
        JTextField where = Parts.all(page, JTextField.class).getFirst();
        SwingUtilities.invokeAndWait(() -> {
            where.setText("okakuola");
            where.postActionEvent();
        });

        Parts.until(() -> table(MAKE, 0).getRowCount() > 0, () -> Parts.texts(page));
        assertEquals(SavedPlanets.OKAKUOLA.id(), saved().placeId());
        List<String> here = Parts.column(table(MAKE, 0), "Product");
        assertTrue(here.contains("Coolant"), here::toString);
        assertTrue(Parts.column(table(MAKE, 0), "Not Here").stream().allMatch(String::isEmpty));

        SwingUtilities.invokeAndWait(() -> Parts.button(page, "Only what this place has everything for").doClick());
        Parts.until(() -> table(MAKE, 0).getRowCount() == 68, () -> table(MAKE, 0).getRowCount());
        assertEquals("false", context.settingsDao.getOrDefault(SettingsDao.PLANET_ONLY_HERE, ""));
    }

    @Test
    void aDoubleClickOpensThePlanOfTheProduct() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0));
        Parts.until(() -> table(MAKE, 0).getRowCount() > 0, () -> Parts.texts(page));
        says(PLAN, "Choose above what you want to make");

        String[] product = new String[1];
        SwingUtilities.invokeAndWait(() -> {
            JTable table = table(MAKE, 0);
            table.setSize(table.getPreferredSize());
            product[0] = Parts.column(table, "Product").get(1);
            Rectangle cell = table.getCellRect(1, 0, true);
            Mouse.click(table, cell, 1);
            Mouse.click(table, cell, 2);
        });

        says(PLAN, product[0] + " a day");
        assertEquals(PLAN, tabs().getSelectedIndex());
        assertEquals(SavedPlanets.id(product[0]), saved().productId());
    }

    @Test
    void thePlanNamesTheCharactersThePlanetsAndWhatItTakes() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0).making(COOLANT, null));
        says(PLAN, "Coolant a day");

        List<String> texts = Parts.texts(tab(PLAN));
        assertTrue(texts.containsAll(List.of("Pilot", "Novice", "What would bring more", "What it takes")),
                texts::toString);
        assertTrue(texts.stream().anyMatch(text -> text.startsWith("Tama ")), texts::toString);
        assertEquals("Coolant", Parts.column(table(PLAN, 0), "Item").getFirst());
        assertTrue(Parts.column(table(PLAN, 0), "Item").contains("Water"));
        assertFalse(context.planetPlanService.setup().bought().contains(WATER));

        SwingUtilities.invokeAndWait(() -> {
            JTable needs = table(PLAN, 0);
            needs.setValueAt(true, Parts.column(needs, "Item").indexOf("Water"), 0);
        });
        Parts.until(() -> "true".equals(Parts.column(table(PLAN, 0), "Buy")
                        .get(Parts.column(table(PLAN, 0), "Item").indexOf("Water"))),
                () -> Parts.column(table(PLAN, 0), "Buy"));
        assertEquals(Set.of(WATER), saved().bought());
    }

    @Test
    void theLoadsOfAColonyAreNamedInFullInTheLettersOfTheScreen() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0).making(COOLANT, null));
        says(PLAN, "Coolant a day");

        SwingUtilities.invokeAndWait(() -> {
            List<JLabel> names = Parts.all(tab(PLAN), JLabel.class).stream()
                    .filter(label -> "CPU".equals(label.getText()) || "Power".equals(label.getText())).toList();
            names.forEach(name -> name.setFont(name.getFont().deriveFont(name.getFont().getSize2D() * 1.5f)));
            for (int pass = 0; pass < 5; pass++) {
                Parts.layOut(page);
            }

            assertFalse(names.isEmpty());
            for (JLabel name : names) {
                assertTrue(name.getWidth() >= name.getFontMetrics(name.getFont()).stringWidth(name.getText()),
                        name::toString);
            }
        });
    }

    @Test
    void onlyAsManyAsWantedArePlanned() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0).making(COOLANT, null));
        says(PLAN, "Coolant a day");

        SwingUtilities.invokeAndWait(() -> {
            Parts.button(page, "Only").doClick();
            JSpinner amount = Parts.all(page, JSpinner.class).stream()
                    .filter(spinner -> Double.valueOf(100).equals(spinner.getValue())).findFirst().orElseThrow();
            amount.setValue(120.0);
        });

        says(PLAN, "120");
        Parts.until(() -> Parts.texts(tab(PLAN)).contains("120"), () -> Parts.texts(tab(PLAN)));
        assertEquals(120.0, saved().perDay());
        SwingUtilities.invokeAndWait(() -> Parts.button(page, "Only").doClick());
        assertEquals(null, saved().perDay());
    }

    @Test
    void aSystemLeftOutTakesItsPlanetsWithIt() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        Parts.until(() -> table(PLACE, 0).getRowCount() == 3, () -> Parts.texts(tab(PLACE)));
        JTable systems = table(PLACE, 0);
        assertEquals(List.of("Jita", "Maurasi", "Perimeter"), Parts.column(systems, "System"));
        assertEquals(List.of("false", "true", "true"), Parts.column(systems, "Use"), "Jita is closed to colonies");
        assertTrue(Parts.texts(tab(PLACE)).contains("All of them are here"));

        SwingUtilities.invokeAndWait(() -> {
            systems.setValueAt(false, 1, 0);
            systems.setValueAt(false, 2, 0);
        });

        says(PLACE, "0 of 15 are here");
        assertEquals(Set.of(SavedPlanets.MAURASI, SavedPlanets.PERIMETER), saved().leftOutSystems());
        assertTrue(Parts.column(table(PLACE, 1), "Where").getFirst().startsWith("None here. It is on "));
    }

    @Test
    void theWayYouWorkIsRemembered() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0));
        Parts.until(() -> table(MAKE, 0).getRowCount() > 0, () -> Parts.texts(page));

        SwingUtilities.invokeAndWait(() -> {
            assertTrue(Parts.button(page, "2 characters, 8 colonies").isVisible());
            Parts.all(page, JSpinner.class).stream().filter(spinner -> Integer.valueOf(3).equals(spinner.getValue()))
                    .findFirst().orElseThrow().setValue(7);
            JComboBox<?> start = Parts.all(page, JComboBox.class).stream()
                    .filter(combo -> "Raw resources".equals(String.valueOf(combo.getSelectedItem()))).findFirst()
                    .orElseThrow();
            start.setSelectedIndex(1);
        });

        assertEquals(7, saved().visitDays());
        assertEquals(PlanetTier.P1, saved().startFrom());
    }

    @Test
    void anotherPageCanAskForAPlan() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0).making(COOLANT, 50.0));
        says(PLAN, "Coolant a day");

        SwingUtilities.invokeAndWait(() -> page.plan(COOLANT));
        assertEquals(50.0, saved().perDay(), "the same product keeps the amount wanted");
        SwingUtilities.invokeAndWait(() -> page.plan(WATER));

        says(PLAN, "Water a day");
        assertEquals(null, saved().perDay());
        assertEquals(PLAN, tabs().getSelectedIndex());
        assertFalse(Parts.all(page, JCheckBox.class).stream().filter(box -> "Only".equals(box.getText()))
                .findFirst().orElseThrow().isSelected());
    }

    @Test
    void thePlaceTabCountsThePlanetsOfEachKind() throws Exception {
        open(PlanetPlanSetup.USUAL.in(SavedPlanets.OKAKUOLA, 0));
        Parts.until(() -> table(PLACE, 0).getRowCount() == 1, () -> Parts.texts(tab(PLACE)));

        long gas = PlanetAtlas.planetsOf(SavedPlanets.TAMA).stream()
                .filter(planet -> planet.type() == PlanetType.GAS).count();
        assertEquals(List.of(gas == 0 ? "" : String.valueOf(gas)), Parts.column(table(PLACE, 0), "Gas"));
    }
}
