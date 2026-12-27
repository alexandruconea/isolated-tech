package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.model.PlanetPlanSetup;
import com.evefarm.service.PlanetScheme.Item;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.Test;

import javax.swing.JTextField;
import javax.swing.SwingUtilities;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanetSchemaPanelTest {

    private static final int ROBOTICS = SavedPlanets.id("Robotics");

    private final List<Integer> planned = new ArrayList<>();
    private final List<Integer> opened = new ArrayList<>();
    private AppContext context = SavedPlanets.open();
    private PlanetSchemaPanel page;

    private void open() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            page = new PlanetSchemaPanel(context, planned::add, opened::add);
            page.setSize(1_400, 900);
            page.onShown();
        });
    }

    private void says(String text) throws Exception {
        Parts.until(() -> Parts.texts(page).stream().anyMatch(shown -> shown.contains(text)),
                () -> Parts.texts(page));
    }

    private JTextField field(String toolTip) {
        return Parts.all(page, JTextField.class).stream()
                .filter(field -> field.getToolTipText() != null && field.getToolTipText().startsWith(toolTip))
                .findFirst().orElseThrow();
    }

    private void enter(JTextField field, String text) throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            field.setText(text);
            field.postActionEvent();
        });
    }

    private PlanetDiagram diagram() {
        return Parts.all(page, PlanetDiagram.class).getFirst();
    }

    @Test
    void theWholeSchemeIsShownBeforeAPlaceIsChosen() throws Exception {
        open();
        says("Point at anything");

        assertEquals(91, diagram().places().nodes().size());
        assertFalse(Parts.button(page, "Plan This").isVisible());
    }

    @Test
    void aPlaceSaysWhatItIsGoodFor() throws Exception {
        open();
        says("Point at anything");

        enter(field("Where your colonies"), "kimotoro");

        says("Kimotoro has all 15 raw resources, enough for all 68 products.");
        assertEquals(SavedPlanets.KIMOTORO.id(), context.planetPlanService.setup().placeId());
    }

    @Test
    void whatIsFoundIsKeptAndCanBePlannedOrFollowedByItsPrice() throws Exception {
        context.planetPlanService.save(PlanetPlanSetup.USUAL.in(SavedPlanets.KIMOTORO, 0));
        open();
        says("Kimotoro has all");

        enter(field("Shows what it is made from"), "robotics");

        SwingUtilities.invokeAndWait(() -> {
            assertEquals(new Item(ROBOTICS), diagram().shown());
            assertTrue(Parts.texts(page).containsAll(List.of("Robotics", "70,000.00 ISK")),
                    () -> Parts.texts(page).toString());
            Parts.button(page, "Plan This").doClick();
            Parts.button(page, "Price History").doClick();
        });
        assertEquals(List.of(ROBOTICS), planned);
        assertEquals(List.of(ROBOTICS), opened);

        enter(field("Shows what it is made from"), "");
        SwingUtilities.invokeAndWait(() -> assertFalse(Parts.button(page, "Plan This").isVisible()));
    }

    @Test
    void anUnknownNameIsRefused() throws Exception {
        open();
        says("Point at anything");

        enter(field("Shows what it is made from"), "Tritanium");

        SwingUtilities.invokeAndWait(() -> {
            assertEquals("error", field("Shows what it is made from").getClientProperty("JComponent.outline"));
            assertEquals(null, diagram().shown());
        });
    }

    @Test
    void theDimmingIsRemembered() throws Exception {
        open();
        says("Point at anything");
        SwingUtilities.invokeAndWait(() -> Parts.button(page, "Dim what isn't there").doClick());
        assertEquals("false", context.settingsDao.getOrDefault(SettingsDao.PLANET_DIM, ""));

        open();
        assertFalse(Parts.button(page, "Dim what isn't there").isSelected());
    }

    @Test
    void whenNothingCanBeReadItSaysSo() throws Exception {
        context = SavedMarket.open();
        open();

        says("couldn't be read from EVE's data");
        says("Couldn't read the planetary products and their prices");
        assertEquals(List.of(), Parts.all(page, PlanetDiagram.class));
    }
}
