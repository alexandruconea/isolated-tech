package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SettingsDao;
import com.evefarm.esi.EsiHttpClient;
import com.evefarm.esi.LoyaltyApi;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;

import javax.swing.AbstractButton;
import javax.swing.JFrame;
import javax.swing.JTable;
import javax.swing.SwingUtilities;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.util.List;

import static com.evefarm.ui.base.Parts.all;
import static com.evefarm.ui.base.Parts.layOut;
import static com.evefarm.ui.base.Parts.until;
import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mockConstruction;

class StandingsPanelTest {

    private static final int NARROW_LEFT = 420;

    private StandingsPanel page;

    @BeforeEach
    void setUp() {
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        new SettingsDao(database).set(SettingsDao.STANDINGS_DIVIDER, String.valueOf(NARROW_LEFT));
        try (MockedConstruction<EsiHttpClient> ignoredClient = mockConstruction(EsiHttpClient.class);
             MockedConstruction<LoyaltyApi> ignoredApi = mockConstruction(LoyaltyApi.class)) {
            AppContext context = new AppContext(database);
            runInTheWindow(() -> page = new StandingsPanel(context.tableServices, context.settingsDao,
                    context.agentImportService, context.standingService, agent -> {
            }));
        }
    }

    private List<Integer> topsOfTheTables() {
        return all(page, JTable.class).stream()
                .map(table -> SwingUtilities.convertPoint(table, new Point(), page).y).toList();
    }

    private AbstractButton filters(int side) {
        return all(page, AbstractButton.class).stream().filter(button -> "Filters".equals(button.getText())).toList()
                .get(side);
    }

    private void layOutAt(int width) {
        page.setSize(width, 700);
        for (int pass = 0; pass < 5; pass++) {
            layOut(page);
        }
    }

    @Test
    void bothTablesStartOnTheSameLineWhateverIsAboveThem() {
        runInTheWindow(() -> {
            layOutAt(1400);
            int top = topsOfTheTables().getFirst();
            assertEquals(List.of(top, top), topsOfTheTables(), "the left side has more lines than the right one");

            filters(1).doClick();
            layOutAt(1400);
            int lower = topsOfTheTables().getFirst();
            assertEquals(List.of(lower, lower), topsOfTheTables(), "filters on the right");

            filters(1).doClick();
            filters(0).doClick();
            layOutAt(1400);
            assertTrue(topsOfTheTables().getFirst() > top);
            assertEquals(1, topsOfTheTables().stream().distinct().count(), "filters on the left");
        });
    }

    @Test
    void openingTheFiltersOfOneTableMovesTheOtherTableToo() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        JFrame window = inTheWindow(JFrame::new);
        try {
            runInTheWindow(() -> {
                window.add(page);
                window.setSize(1000, 700);
                window.addNotify();
            });
            List<Integer> closed = topsOnceSettled(window);
            runInTheWindow(() -> filters(0).doClick());
            List<Integer> open = topsOnceSettled(window);
            runInTheWindow(() -> filters(0).doClick());

            assertEquals(closed, topsOnceSettled(window));
            assertEquals(closed.getFirst(), closed.getLast());
            assertEquals(open.getFirst(), open.getLast());
            assertTrue(open.getFirst() > closed.getFirst());
        } finally {
            runInTheWindow(window::dispose);
        }
    }

    private List<Integer> topsOnceSettled(JFrame window) throws Exception {
        int[] calm = new int[1];
        until(() -> {
            calm[0] = window.isValid() ? calm[0] + 1 : 0;
            window.validate();
            return calm[0] > 1;
        }, this::topsOfTheTables);
        return topsOfTheTables();
    }
}
