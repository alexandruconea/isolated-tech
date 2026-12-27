package com.evefarm.ui;

import com.evefarm.db.Database;
import com.evefarm.db.MigrationRunner;
import com.evefarm.db.dao.SavedFilterDao;
import com.evefarm.db.dao.TableColumnStateDao;
import com.evefarm.model.LoyaltyPointHistoryRow;
import com.evefarm.service.ItemIconService;
import com.evefarm.service.LoyaltyPointService;
import com.evefarm.service.SavedFilterService;
import com.evefarm.service.TableServices;
import com.evefarm.ui.base.Parts;
import com.evefarm.util.LogLines;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import javax.swing.JComboBox;
import javax.swing.JTable;
import java.awt.GraphicsEnvironment;
import java.util.List;

import static com.evefarm.util.Elsewhere.inTheWindow;
import static com.evefarm.util.Elsewhere.runInTheWindow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class LoyaltyPointHistoryDialogTest {

    private final LoyaltyPointService loyaltyPoints = mock(LoyaltyPointService.class);
    private LoyaltyPointHistoryDialog dialog;

    private static LoyaltyPointHistoryRow row(String character, long points, Long change, String at) {
        return new LoyaltyPointHistoryRow(character.hashCode(), character, 1000130, "Sisters of EVE", points, change,
                at);
    }

    private void open() {
        assumeFalse(GraphicsEnvironment.isHeadless());
        Database database = new Database(":memory:");
        MigrationRunner.run(database);
        TableServices tables = new TableServices(new TableColumnStateDao(database),
                new SavedFilterService(new SavedFilterDao(database)), mock(ItemIconService.class));
        dialog = inTheWindow(() -> new LoyaltyPointHistoryDialog(null, tables, loyaltyPoints));
    }

    @AfterEach
    void close() {
        if (dialog != null) {
            runInTheWindow(dialog::dispose);
        }
    }

    private List<String> column(String header) {
        return Parts.column(Parts.all(dialog, JTable.class).getFirst(), header);
    }

    private void until(String count) throws Exception {
        Parts.until(() -> Parts.texts(dialog).contains(count), () -> Parts.texts(dialog));
    }

    @Test
    void theChangesOfEveryCharacterAreShownAndCanBeNarrowedToOne() throws Exception {
        when(loyaltyPoints.getHistory()).thenReturn(List.of(
                row("Sabina", 12_500, 2_500L, "2026-12-27T20:00:00Z"),
                row("Malpais Legate", 400, -99_600L, "2026-12-27T19:00:00Z"),
                row("Sabina", 10_000, null, "2026-12-26T20:00:00Z")));
        open();
        until("3 changes");
        assertEquals(List.of("+2,500", "-99,600", ""), column("Change"));
        assertEquals(List.of("12,500", "400", "10,000"), column("LP"));

        JComboBox<?> characters = Parts.all(dialog, JComboBox.class).getFirst();
        assertEquals(3, characters.getItemCount());
        runInTheWindow(() -> characters.setSelectedItem("Malpais Legate"));

        until("1 changes");
        assertEquals(List.of("400"), column("LP"));
        runInTheWindow(() -> characters.setSelectedItem("All characters"));
        until("3 changes");
    }

    @Test
    void anEmptyHistorySaysWhenItIsSaved() throws Exception {
        when(loyaltyPoints.getHistory()).thenReturn(List.of());
        open();

        until("No LP changes saved yet. They are saved each time LP is updated.");
    }

    @Test
    void aHistoryThatCannotBeReadIsTold() throws Exception {
        when(loyaltyPoints.getHistory()).thenThrow(new IllegalStateException("The database is closed"));
        try (LogLines ignored = new LogLines("com.evefarm")) {
            open();

            until("Couldn't load the LP history - see the log");
        }
    }
}
