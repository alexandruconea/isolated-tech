package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.BusyDatabase;
import com.evefarm.db.Database;
import com.evefarm.db.dao.AbyssalRunDao;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.model.AbyssFleet;
import com.evefarm.model.AbyssTier;
import com.evefarm.model.AbyssWeather;
import com.evefarm.model.AbyssalCargo;
import com.evefarm.model.AbyssalLoot;
import com.evefarm.model.AbyssalRun;
import com.evefarm.service.AbyssRunService.Details;
import com.evefarm.ui.base.BackgroundLoader;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import javax.swing.JComboBox;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;

class AbyssPanelTest {

    private static final long PILOT = 2_124_165_849L;
    private static final AbyssalCargo CARGO = new AbyssalCargo("Hammerhead II\t5", "Hammerhead II\t4");
    private static final List<AbyssalLoot> LOOT = List.of(
            new AbyssalLoot(48121, "Triglavian Survey Database", 12, 100_000.0));

    private final AtomicReference<Database> database = new AtomicReference<>();
    private AbyssPanel page;
    private JTable runs;

    @BeforeEach
    void open() throws Exception {
        AppContext context = SavedMarket.open(opened -> {
            database.set(opened);
            new CharacterDao(opened).upsert(PILOT, "Malpais Legate", List.of(), "owner");
            new AbyssalRunDao(opened).save(new AbyssalRun(0, PILOT, "Malpais Legate",
                    Instant.parse("2026-10-02T21:00:00Z"), 872, null, null, null, null, "Gila", true, 1_200_000, null,
                    null), LOOT, CARGO);
        });
        page = inTheWindow(() -> new AbyssPanel(context, (title, text) -> {
        }));
        runs = Parts.all(page, JTable.class).getFirst();
        Parts.until(() -> runs.getRowCount() == 1, runs::getRowCount);
    }

    @Test
    void aRunIsDeletedWithoutMakingTheWindowWait() throws Exception {
        try (BusyDatabase ignored = new BusyDatabase(database.get())) {
            inTheWindow(() -> {
                try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
                    dialogs.when(() -> JOptionPane.showConfirmDialog(any(), any(), any(), anyInt(), anyInt()))
                            .thenReturn(JOptionPane.YES_OPTION);
                    runs.setRowSelectionInterval(0, 0);
                    Parts.button(page, "Delete").doClick();
                }
                return null;
            });
            assertEquals(1, runs.getRowCount(), "it isn't deleted yet");
        }

        Parts.until(() -> runs.getRowCount() == 0, runs::getRowCount);
    }

    @Test
    void theStatisticsAreGroupedAsChosen() throws Exception {
        AbyssalRunDao saved = new AbyssalRunDao(database.get());
        Instant start = Instant.parse("2026-10-03T21:00:00Z");
        saved.save(new AbyssalRun(0, PILOT, "Malpais Legate", start, 600, AbyssTier.RAGING, AbyssWeather.GAMMA,
                AbyssFleet.CRUISER, null, "Gila", true, 30_000_000, 10_000_000.0, null), List.of());
        saved.save(new AbyssalRun(0, PILOT, "Malpais Legate", start, null, AbyssTier.RAGING, AbyssWeather.DARK,
                AbyssFleet.FRIGATES, null, "Hawk", false, 0, 10_000_000.0, null), List.of());
        inTheWindow(() -> {
            page.onShown();
            return null;
        });
        Parts.until(() -> runs.getRowCount() == 3, runs::getRowCount);

        assertTrue(Parts.texts(page).contains("3 runs, 1 lost  ·  Profit 11.2M ISK  ·  Average 3.73M ISK per run in "
                + "12:16  ·  51.85M ISK/h"), () -> Parts.texts(page).toString());
        assertEquals(List.of("T4 Raging", "Unknown"), groupedBy("Tier"));
        assertEquals(List.of("T4 Raging Dark", "T4 Raging Gamma", "Unknown"), groupedBy("Filament"));
        assertEquals(List.of("1 Cruiser", "3 Frigates", "Unknown"), groupedBy("Fleet"));
    }

    private List<String> groupedBy(String choice) {
        return inTheWindow(() -> {
            Parts.all(page, JComboBox.class).stream().filter(combo -> "Tier".equals(combo.getItemAt(0))).findFirst()
                    .orElseThrow().setSelectedItem(choice);
            return Parts.column(Parts.all(page, JTable.class).get(1), "Group");
        });
    }

    @Test
    void aRunIsOpenedWithItsCargoAndLoot() throws Exception {
        assumeFalse(GraphicsEnvironment.isHeadless());
        List<Object> opened = new CopyOnWriteArrayList<>();
        MockedConstruction<AbyssRunDialog> windows = inTheWindow(() -> {
            MockedConstruction<AbyssRunDialog> made = mockConstruction(AbyssRunDialog.class,
                    (window, call) -> opened.add(call.arguments().get(3)));
            runs.setRowSelectionInterval(0, 0);
            Parts.button(page, "Edit...").doClick();
            Parts.button(page, "Edit...").doClick();
            Parts.button(page, "Add Run...").doClick();
            return made;
        });

        Parts.until(() -> opened.size() == 2, () -> opened);
        BackgroundLoader.load(() -> 1, one -> windows.close(), "nothing", failure -> {
        });
        Parts.until(windows::isClosed, () -> opened);

        assertEquals(List.of(Details.OF_A_NEW_RUN, new Details(CARGO, LOOT, true)), opened);
    }
}
