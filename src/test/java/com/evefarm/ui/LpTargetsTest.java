package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.EntityNameCacheDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.LoyaltyApi;
import com.evefarm.model.LpTargets;
import com.evefarm.model.NpcCorporationRow;
import com.evefarm.model.Party;
import com.evefarm.ui.LpTargetsDialog.Row;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JLabel;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.Component;
import java.awt.Container;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.when;

class LpTargetsTest {

    private static final long CALDARI_NAVY = 1000035;
    private static final long SISTERS = 1000130;

    private AppContext context;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class,
                     (api, call) -> when(api.listNpcCorporationIds()).thenReturn(List.of(CALDARI_NAVY, SISTERS)))) {
            context = new AppContext(database);
        }
        new EntityNameCacheDao(database).saveAll(List.of(
                new Party(CALDARI_NAVY, "Caldari Navy", "corporation"),
                new Party(SISTERS, "Sisters of EVE", "corporation")));
    }

    private static <T extends Component> List<T> all(Container parent, Class<T> type) {
        List<T> found = new ArrayList<>();
        for (Component child : parent.getComponents()) {
            if (type.isInstance(child)) {
                found.add(type.cast(child));
            }
            if (child instanceof Container container) {
                found.addAll(all(container, type));
            }
        }
        return found;
    }

    private static JButton button(Container parent, String text) {
        return all(parent, JButton.class).stream().filter(button -> text.equals(button.getText())).findFirst()
                .orElseThrow();
    }

    private static String label(Container parent, String start) {
        return all(parent, JLabel.class).stream().map(JLabel::getText)
                .filter(text -> text != null && text.startsWith(start)).findFirst().orElseThrow();
    }

    @Test
    void theTargetIsWrittenWithoutEmptyCents() {
        assertEquals("1,200 ISK/LP", LpTargetText.of(1_200));
        assertEquals("850.50 ISK/LP", LpTargetText.of(850.5));
        assertEquals("800 ISK/LP", LpTargetText.of(new LpTargets.Worth(5, 800.0)));
        assertEquals("your ISK/LP targets", LpTargetText.of(new LpTargets.Worth(5, null)));
    }

    @Test
    void theListIsInTheOrderOfTheNames() {
        LpTargets targets = new LpTargets(500, Map.of(SISTERS, 900.0, CALDARI_NAVY, 0.0, 7L, 1_000.0));

        Map<Long, String> names = Map.of(CALDARI_NAVY, "Caldari Navy", SISTERS, "Sisters of EVE");
        assertEquals(List.of(new Row(7, "#7", 1_000), new Row(CALDARI_NAVY, "Caldari Navy", 0),
                new Row(SISTERS, "Sisters of EVE", 900)),
                LpTargetsDialog.rows(targets, id -> names.getOrDefault(id, "#" + id)));
    }

    @Test
    void offersShowTheTargetOfTheChosenCorporation() throws Exception {
        context.lpTargetSettings.setDefault(700);
        context.lpTargetSettings.set(SISTERS, 1_250);
        AtomicReference<LpStorePanel> panel = new AtomicReference<>();
        SwingUtilities.invokeAndWait(() -> panel.set(new LpStorePanel(context)));
        AtomicReference<JComboBox<?>> corporations = new AtomicReference<>();
        Instant deadline = Instant.now().plusSeconds(10);
        while (corporations.get() == null && Instant.now().isBefore(deadline)) {
            Thread.sleep(5);
            SwingUtilities.invokeAndWait(() -> corporations.set(all(panel.get(), JComboBox.class).stream()
                    .filter(combo -> "Caldari Navy".equals(combo.getSelectedItem())).findFirst().orElse(null)));
        }

        SwingUtilities.invokeAndWait(() -> {
            assertEquals("Target: 700 ISK/LP", label(panel.get(), "Target:"), "the one of every other corporation");
            corporations.get().setSelectedItem("Sisters of EVE");
            assertEquals("Target: 1,250 ISK/LP", label(panel.get(), "Target:"));
            assertTrue(button(panel.get(), "Set ISK/LP Target...").isEnabled());
        });
    }

    @Test
    void aTargetIsRemovedFromTheList() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        context.lpTargetSettings.set(CALDARI_NAVY, 900);
        context.lpTargetSettings.set(SISTERS, 1_250);
        AtomicInteger changes = new AtomicInteger();
        SwingUtilities.invokeAndWait(() -> {
            LpTargetsDialog dialog = new LpTargetsDialog(null, context.tableServices, context.lpTargetSettings,
                    context.entityNameCacheService, List.of(
                    new NpcCorporationRow(CALDARI_NAVY, "Caldari Navy"),
                    new NpcCorporationRow(SISTERS, "Sisters of EVE")), SISTERS, changes::incrementAndGet);
            JTable table = all(dialog, JTable.class).getFirst();
            assertEquals("Every other corporation: 500 ISK/LP", label(dialog, "Every other corporation"));
            assertFalse(button(dialog, "Add...").isEnabled(), "both corporations have a target");
            assertFalse(button(dialog, "Remove").isEnabled());

            table.changeSelection(1, 0, false, false);
            assertTrue(button(dialog, "Edit...").isEnabled());
            button(dialog, "Remove").doClick();

            assertEquals(1, table.getRowCount());
            assertEquals(Map.of(CALDARI_NAVY, 900.0), context.lpTargetSettings.targets().own());
            assertEquals(1, changes.get());
            assertTrue(button(dialog, "Add...").isEnabled());
            dialog.dispose();
        });
    }
}
