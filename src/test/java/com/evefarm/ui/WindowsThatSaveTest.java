package com.evefarm.ui;

import com.evefarm.app.AppContext;
import com.evefarm.db.BusyDatabase;
import com.evefarm.db.Database;
import com.evefarm.db.dao.CharacterDao;
import com.evefarm.db.dao.SkillPointFilterDao;
import com.evefarm.db.dao.SnapshotDao;
import com.evefarm.model.SkillPointFilter;
import com.evefarm.model.TrackerSnapshot;
import com.evefarm.ui.base.Parts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import javax.swing.JCheckBox;
import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTable;
import java.awt.GraphicsEnvironment;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mockStatic;

class WindowsThatSaveTest {

    private static final long PILOT = 1L;
    private static final long ALT = 2L;
    private static final Instant MORNING = Instant.parse("2026-10-01T08:00:00Z");
    private static final Instant EVENING = Instant.parse("2026-10-01T20:00:00Z");
    private static final List<TrackerSnapshot> SNAPSHOTS = List.of(snapshot(MORNING), snapshot(EVENING));

    private final AtomicInteger changes = new AtomicInteger();
    private Database database;
    private AppContext context;
    private SnapshotDao snapshots;

    private static TrackerSnapshot snapshot(Instant at) {
        return TrackerSnapshot.of(PILOT, at, 100, 0, 0, 0, 0, 0, 0, 0, 0, 5_000_000, 0, 0);
    }

    @BeforeEach
    void setUp() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        context = SavedMarket.open(opened -> {
            database = opened;
            CharacterDao characters = new CharacterDao(opened);
            characters.upsert(PILOT, "Malpais Legate", List.of(), "owner");
            characters.upsert(ALT, "Sabina", List.of(), "owner");
            snapshots = new SnapshotDao(opened);
            SNAPSHOTS.forEach(snapshots::insert);
        });
    }

    private void pressWhileTheDatabaseIsBusy(JDialog dialog, String button) throws Exception {
        try (BusyDatabase ignored = new BusyDatabase(database)) {
            inTheWindow(() -> {
                try (MockedStatic<JOptionPane> dialogs = mockStatic(JOptionPane.class)) {
                    dialogs.when(() -> JOptionPane.showConfirmDialog(any(), any(), any(), anyInt()))
                            .thenReturn(JOptionPane.YES_OPTION);
                    dialogs.when(() -> JOptionPane.showConfirmDialog(any(), any(), any(), anyInt(), anyInt()))
                            .thenReturn(JOptionPane.OK_OPTION);
                    Parts.button(dialog, button).doClick();
                }
                return null;
            });
            assertTrue(dialog.isDisplayable(), "it isn't saved yet");
            assertEquals(0, changes.get(), "it isn't saved yet");
        }
    }

    private static void close(JDialog dialog) {
        inTheWindow(() -> {
            dialog.dispose();
            return null;
        });
    }

    private static JTable tableOf(JDialog dialog) {
        return Parts.all(dialog, JTable.class).getFirst();
    }

    @Test
    void theSkillPointFiltersAreSavedAndThenTheirWindowCloses() throws Exception {
        SkillPointFilterDao filters = new SkillPointFilterDao(database);
        filters.save(Map.of(ALT, new SkillPointFilter(false, 6_000_000)));
        SkillPointFilterDialog dialog = inTheWindow(() -> new SkillPointFilterDialog(null,
                context.trackerHistoryService, context.characterService, context.itemIconService,
                context.trackerHistoryService.skillPointFilters()));
        List<JCheckBox> tracked = Parts.all(dialog, JCheckBox.class);
        assertEquals(List.of(true, false), tracked.stream().map(JCheckBox::isSelected).toList());

        inTheWindow(() -> {
            tracked.forEach(JCheckBox::doClick);
            return null;
        });
        pressWhileTheDatabaseIsBusy(dialog, "Save");

        Parts.until(() -> !dialog.isDisplayable(), filters::byCharacter);
        assertEquals(Map.of(PILOT, new SkillPointFilter(false, 0), ALT, new SkillPointFilter(true, 6_000_000)),
                filters.byCharacter());
    }

    @Test
    void theChosenSnapshotsAreDeletedWithoutMakingTheWindowWait() throws Exception {
        SnapshotManagerDialog dialog = inTheWindow(() -> new SnapshotManagerDialog(null, context.tableServices,
                context.characterService, context.corporationService, context.trackerHistoryService, SNAPSHOTS,
                changes::incrementAndGet));
        inTheWindow(() -> {
            tableOf(dialog).selectAll();
            return null;
        });

        pressWhileTheDatabaseIsBusy(dialog, "Delete Selected");

        Parts.until(() -> tableOf(dialog).getRowCount() == 0, () -> tableOf(dialog).getRowCount());
        assertEquals(1, changes.get());
        assertTrue(Parts.texts(dialog).contains("0 snapshots"), () -> Parts.texts(dialog).toString());
        assertEquals(List.of(), snapshots.listBetween(Set.of(PILOT), MORNING, EVENING));
        close(dialog);
    }

    @Test
    void aCharacterIsRemovedWithoutMakingTheWindowWait() throws Exception {
        CharactersDialog dialog = inTheWindow(() -> new CharactersDialog(null, context, changes::incrementAndGet));
        inTheWindow(() -> {
            tableOf(dialog).setRowSelectionInterval(0, 0);
            return null;
        });

        pressWhileTheDatabaseIsBusy(dialog, "Remove");

        Parts.until(() -> changes.get() == 1, changes::get);
        assertEquals(List.of("Sabina"), Parts.column(tableOf(dialog), "Character"));
        assertTrue(Parts.button(dialog, "Remove").isEnabled());
        close(dialog);
    }
}
